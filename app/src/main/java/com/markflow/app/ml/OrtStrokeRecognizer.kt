package com.markflow.app.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.markflow.app.domain.handwriting.CharCluster
import com.markflow.app.domain.handwriting.InferenceBackend
import com.markflow.app.domain.handwriting.RecognitionCandidate
import com.markflow.app.domain.handwriting.StrokeFeatureEncoder
import com.markflow.app.domain.handwriting.infer.StrokeRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import kotlin.math.exp

/**
 * Offline ONNX Runtime stroke recognizer for ximeiorg/ochwpro (StrokeTransformer).
 * Defaults to CPU (XNNPACK) for rock-solid Android 17 (16 KB page) compatibility.
 * Experimental QNN HTP v73 acceleration is attempted only when explicitly requested
 * and falls back silently to CPU if vendor QNN libraries or firmware are unavailable.
 */
class OrtStrokeRecognizer(
    private val context: Context
) : StrokeRecognizer {

    private val mutex = Mutex()
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var labels: List<String> = emptyList()
    private var currentBackend: InferenceBackend = InferenceBackend.CPU_XNNPACK
    private var preferredBackend: InferenceBackend = InferenceBackend.CPU_XNNPACK
    private var initialized: Boolean = false
    private var available: Boolean = false

    override val isAvailable: Boolean
        get() = available

    override val activeBackend: InferenceBackend
        get() = currentBackend

    suspend fun warmUp(backend: InferenceBackend = InferenceBackend.CPU_XNNPACK) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                preferredBackend = backend
                ensureSessionLocked()
            }
        }
    }

    override suspend fun setPreferredBackend(backend: InferenceBackend) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (preferredBackend == backend && initialized) return@withLock
                preferredBackend = backend
                session?.close()
                session = null
                initialized = false
                ensureSessionLocked()
            }
        }
    }

    override suspend fun recognize(
        cluster: CharCluster,
        topK: Int
    ): List<RecognitionCandidate> = withContext(Dispatchers.Default) {
        if (cluster.strokes.isEmpty()) return@withContext emptyList()
        mutex.withLock {
            if (!ensureSessionLocked()) return@withLock emptyList()
            val ortEnv = env ?: return@withLock emptyList()
            val ortSession = session ?: return@withLock emptyList()
            if (labels.isEmpty()) return@withLock emptyList()

            val strokesVec = cluster.strokes.map { stroke -> stroke.points.map { it.pos } }
            val encoded = StrokeFeatureEncoder.encodeForOchwpro(strokesVec, StrokeFeatureEncoder.OCHWPRO_SEQ_LEN)

            val inputShape = longArrayOf(
                1L,
                encoded.seqLen.toLong(),
                StrokeFeatureEncoder.OCHWPRO_FEAT_DIM.toLong()
            )
            val maskBatch = arrayOf(encoded.mask)

            val logits = runCatching {
                OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(encoded.features), inputShape).use { inputTensor ->
                    OnnxTensor.createTensor(ortEnv, maskBatch).use { maskTensor ->
                        val inputs = HashMap<String, OnnxTensor>(2)
                        inputs["input"] = inputTensor
                        inputs["mask"] = maskTensor
                        ortSession.run(inputs).use { results ->
                            val raw = results[0].value
                            when (raw) {
                                is Array<*> -> (raw.firstOrNull() as? FloatArray)
                                is FloatArray -> raw
                                else -> null
                            }
                        }
                    }
                }
            }.getOrNull() ?: return@withLock emptyList()

            extractTopK(logits, labels, topK)
        }
    }

    override fun close() {
        runCatching { session?.close() }
        session = null
        initialized = false
        available = false
    }

    private fun ensureSessionLocked(): Boolean {
        if (initialized) return available
        initialized = true
        return runCatching {
            val loadedLabels = loadLabels()
            if (loadedLabels.isEmpty()) {
                available = false
                return false
            }
            val modelFile = extractAssetIfNeeded(MODEL_ASSET_PATH, "ochwpro.onnx")
                ?: run {
                    available = false
                    return false
                }

            val ortEnv = env ?: OrtEnvironment.getEnvironment().also { env = it }
            val created = if (preferredBackend == InferenceBackend.QNN_HTP_V73_OPTIONAL) {
                tryCreateQnnSession(ortEnv, modelFile) ?: run {
                    currentBackend = InferenceBackend.CPU_XNNPACK
                    createCpuSession(ortEnv, modelFile)
                }
            } else {
                currentBackend = InferenceBackend.CPU_XNNPACK
                createCpuSession(ortEnv, modelFile)
            }

            labels = loadedLabels
            session = created
            available = true
            true
        }.getOrElse {
            currentBackend = InferenceBackend.CPU_XNNPACK
            available = false
            false
        }
    }

    private fun createCpuSession(env: OrtEnvironment, modelFile: File): OrtSession {
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        return opts.use { env.createSession(modelFile.absolutePath, it) }
    }

    private fun tryCreateQnnSession(env: OrtEnvironment, modelFile: File): OrtSession? {
        return runCatching {
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            try {
                // Invoke via reflection so older/variant ORT builds compile cleanly and fall back safely.
                val addQnnMethod = opts.javaClass.getMethod("addQnn", Map::class.java)
                val qnnOptions = mapOf(
                    "backend_path" to "libQnnHtp.so",
                    "htp_performance_mode" to "burst"
                )
                addQnnMethod.invoke(opts, qnnOptions)
                val qnnSession = env.createSession(modelFile.absolutePath, opts)
                currentBackend = InferenceBackend.QNN_HTP_V73_OPTIONAL
                qnnSession
            } finally {
                opts.close()
            }
        }.getOrNull()
    }

    private fun loadLabels(): List<String> {
        return runCatching {
            context.assets.open(LABELS_ASSET_PATH).bufferedReader(Charsets.UTF_8).use { reader ->
                reader.readLines().filter { it.isNotEmpty() }
            }
        }.getOrDefault(emptyList())
    }

    private fun extractAssetIfNeeded(assetPath: String, fileName: String): File? {
        val dir = File(context.filesDir, "ml_cache").apply { mkdirs() }
        val target = File(dir, fileName)
        if (target.exists() && target.length() > 1024L) {
            return target
        }
        return runCatching {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            }
            target
        }.getOrNull()
    }

    private fun extractTopK(
        logits: FloatArray,
        labelList: List<String>,
        topK: Int
    ): List<RecognitionCandidate> {
        val count = minOf(logits.size, labelList.size)
        if (count <= 0) return emptyList()

        var maxLogit = Float.NEGATIVE_INFINITY
        for (i in 0 until count) {
            if (logits[i] > maxLogit) maxLogit = logits[i]
        }
        var expSum = 0.0
        for (i in 0 until count) {
            expSum += exp((logits[i] - maxLogit).toDouble())
        }
        if (expSum <= 0.0) return emptyList()

        val k = topK.coerceIn(1, count)
        val topIndices = IntArray(k) { -1 }
        val topScores = FloatArray(k) { Float.NEGATIVE_INFINITY }

        for (i in 0 until count) {
            val score = logits[i]
            if (score <= topScores[k - 1]) continue
            var pos = k - 1
            while (pos > 0 && score > topScores[pos - 1]) {
                topScores[pos] = topScores[pos - 1]
                topIndices[pos] = topIndices[pos - 1]
                pos--
            }
            topScores[pos] = score
            topIndices[pos] = i
        }

        val out = ArrayList<RecognitionCandidate>(k)
        for (j in 0 until k) {
            val idx = topIndices[j]
            if (idx < 0) continue
            val prob = (exp((topScores[j] - maxLogit).toDouble()) / expSum).toFloat()
            out.add(RecognitionCandidate(text = labelList[idx], confidence = prob))
        }
        return out
    }

    companion object {
        const val MODEL_ASSET_PATH = "models/ochwpro.onnx"
        const val LABELS_ASSET_PATH = "models/labels.txt"
    }
}

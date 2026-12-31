package com.markflow.app.ml

import android.content.Context
import android.content.Intent
import com.markflow.app.data.HandwritingDatasetStore
import com.markflow.app.domain.engine.AnnotationController
import com.markflow.app.domain.handwriting.CapturedStroke
import com.markflow.app.domain.handwriting.CharCluster
import com.markflow.app.domain.handwriting.CharSegmenter
import com.markflow.app.domain.handwriting.HandwritingAiStatus
import com.markflow.app.domain.handwriting.HandwritingStyleMode
import com.markflow.app.domain.handwriting.HanziSkeletonStore
import com.markflow.app.domain.handwriting.InferenceBackend
import com.markflow.app.domain.handwriting.SkeletonMorphBeautifier
import com.markflow.app.domain.handwriting.StrokeBounds
import com.markflow.app.domain.handwriting.StrokeFeatureEncoder
import com.markflow.app.domain.handwriting.TrainingPair
import com.markflow.app.domain.handwriting.infer.StrokeRefinerRuntime
import com.markflow.app.domain.handwriting.train.AdamWTrainer
import com.markflow.app.domain.handwriting.train.StrokeTrainerBackend
import com.markflow.app.domain.handwriting.train.TrainConfig
import com.markflow.app.domain.model.StrokePoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Coordinates offline recognition (ochwpro ONNX), Make Me a Hanzi skeleton fusion,
 * local sample collection, and decoupled in-app residual training.
 */
class HandwritingAiCoordinator(
    context: Context,
    private val controller: AnnotationController,
    private val scope: CoroutineScope,
    private val trainer: StrokeTrainerBackend = AdamWTrainer()
) {
    private val appContext = context.applicationContext
    private val datasetStore = HandwritingDatasetStore(appContext)
    private val recognizer = OrtStrokeRecognizer(appContext)
    private val refinerRuntime = StrokeRefinerRuntime()

    private var skeletonStore: HanziSkeletonStore = HanziSkeletonStore.empty()
    private val clusterIdGen = AtomicLong(1L)
    private var pendingStrokes = mutableListOf<CapturedStroke>()
    private var pendingDensityScale: Float = 2.5f
    private var debounceJob: Job? = null
    private var trainJob: Job? = null
    private var lastCompletedCluster: CharCluster? = null
    private var currentModelVersion: Int = 0

    private val _status = MutableStateFlow(HandwritingAiStatus())
    val status: StateFlow<HandwritingAiStatus> = _status.asStateFlow()

    init {
        controller.onPenStrokeCommitted = { elementId, points, densityScale, timestampMs ->
            onStrokeCommitted(elementId, points, densityScale, timestampMs)
        }
        scope.launch(Dispatchers.IO) {
            skeletonStore = datasetStore.loadSkeletonStore()
            val savedModel = datasetStore.loadActiveModel()
            if (savedModel != null) {
                refinerRuntime.loadModel(savedModel.first)
                currentModelVersion = savedModel.second
            }
            recognizer.warmUp(controller.state.value.inferenceBackend)
            val (normal, good) = datasetStore.countSamples()
            _status.update {
                it.copy(
                    isModelLoaded = recognizer.isAvailable,
                    activeBackendLabel = recognizer.activeBackend.label,
                    skeletonCount = skeletonStore.entryCount,
                    sampleCount = normal,
                    goodSampleCount = good,
                    modelVersion = currentModelVersion,
                    canRollback = datasetStore.canRollback()
                )
            }
        }
    }

    fun switchInferenceBackend(backend: InferenceBackend) {
        scope.launch(Dispatchers.IO) {
            recognizer.setPreferredBackend(backend)
            val actual = recognizer.activeBackend
            val note = if (backend == InferenceBackend.QNN_HTP_V73_OPTIONAL && actual != backend) {
                "当前环境未检测到兼容 NPU 库，已回退 CPU"
            } else {
                "推理后端：${actual.label}"
            }
            _status.update {
                it.copy(
                    isModelLoaded = recognizer.isAvailable,
                    activeBackendLabel = actual.label,
                    statusMessage = note
                )
            }
        }
    }

    private fun onStrokeCommitted(
        elementId: Long,
        points: List<StrokePoint>,
        densityScale: Float,
        timestampMs: Long
    ) {
        val state = controller.state.value
        val shouldProcess = state.collectHandwritingSamples ||
            state.handwritingStyleMode == HandwritingStyleMode.AI_HYBRID
        if (!shouldProcess || points.size < 2) return

        val captured = CharSegmenter.createCapturedStroke(elementId, points, timestampMs)
        val prevCluster = if (pendingStrokes.isEmpty()) {
            null
        } else {
            CharCluster(
                id = 0L,
                strokes = pendingStrokes.toList(),
                bounds = pendingStrokes.map { it.bounds }.reduce { a, b -> a.union(b) },
                createdAtMs = pendingStrokes.first().createdAtMs
            )
        }

        if (prevCluster != null && !CharSegmenter.shouldMergeIntoCluster(prevCluster, captured, densityScale)) {
            val flushCopy = pendingStrokes.toList()
            val flushDensity = pendingDensityScale
            pendingStrokes = mutableListOf(captured)
            pendingDensityScale = densityScale
            scope.launch { finalizeCluster(flushCopy, flushDensity) }
        } else {
            pendingStrokes.add(captured)
            pendingDensityScale = densityScale
        }

        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(CharSegmenter.DEFAULT_CHAR_PAUSE_MS)
            val flushCopy = pendingStrokes.toList()
            val flushDensity = pendingDensityScale
            if (flushCopy.isNotEmpty()) {
                pendingStrokes.clear()
                finalizeCluster(flushCopy, flushDensity)
            }
        }
    }

    private suspend fun finalizeCluster(
        strokes: List<CapturedStroke>,
        @Suppress("UNUSED_PARAMETER") densityScale: Float
    ) {
        if (strokes.isEmpty()) return
        val bounds = strokes.map { it.bounds }.reduce { a, b -> a.union(b) }
        var cluster = CharCluster(
            id = clusterIdGen.getAndIncrement(),
            strokes = strokes,
            bounds = bounds,
            createdAtMs = strokes.first().createdAtMs
        )

        val candidates = if (recognizer.isAvailable) {
            recognizer.recognize(cluster, topK = 5)
        } else {
            emptyList()
        }
        val best = candidates.firstOrNull()
        cluster = cluster.copy(
            recognizedChar = best?.text,
            confidence = best?.confidence ?: 0f
        )
        lastCompletedCluster = cluster

        val uiState = controller.state.value
        if (uiState.collectHandwritingSamples) {
            withContext(Dispatchers.IO) {
                datasetStore.appendSample(
                    cluster = cluster,
                    recognizedChar = best?.text,
                    confidence = best?.confidence ?: 0f,
                    isGood = false
                )
            }
        }

        val (normal, good) = withContext(Dispatchers.IO) { datasetStore.countSamples() }
        _status.update {
            it.copy(
                sampleCount = normal,
                goodSampleCount = good,
                lastRecognizedChar = best?.text ?: it.lastRecognizedChar,
                lastRecognizedConfidence = best?.confidence ?: it.lastRecognizedConfidence,
                lastCandidates = if (candidates.isNotEmpty()) candidates else it.lastCandidates
            )
        }

        if (uiState.handwritingStyleMode == HandwritingStyleMode.AI_HYBRID) {
            applyAiRefinement(cluster, uiState.kaiBlendAlpha)
        }
    }

    private suspend fun applyAiRefinement(
        cluster: CharCluster,
        kaiBlendAlpha: Float
    ) = withContext(Dispatchers.Default) {
        var workingStrokes = cluster.strokes.map { it.points }
        var changed = false

        // 1. Personal residual neural refiner (hot-swapped, zero recompile).
        if (refinerRuntime.hasModel) {
            val personalStrength = (1f - kaiBlendAlpha * 0.65f).coerceIn(0.25f, 1f)
            workingStrokes = workingStrokes.map { strokePts ->
                refinerRuntime.refine(strokePts, strength = personalStrength)
            }
            changed = true
        }

        // 2. Optional Kai skeleton morph blended by slider (safe fallback on low confidence or mismatch).
        val recognized = cluster.recognizedChar
        if (kaiBlendAlpha > 0.01f && !recognized.isNullOrEmpty()) {
            val medians = skeletonStore.lookup(recognized)
            val morphed = SkeletonMorphBeautifier.alignAndBlend(
                userStrokes = workingStrokes,
                confidence = cluster.confidence,
                templateMedians = medians,
                kaiBlendAlpha = kaiBlendAlpha,
                characterBounds = cluster.bounds
            )
            if (morphed != null) {
                workingStrokes = morphed.strokes
                changed = true
            }
        }

        if (changed) {
            val replacements = LinkedHashMap<Long, List<StrokePoint>>(cluster.strokes.size)
            for (i in cluster.strokes.indices) {
                replacements[cluster.strokes[i].elementId] = workingStrokes[i]
            }
            controller.applyAiStrokeReplacements(replacements)
        }
    }

    fun markLastClusterGood() {
        val cluster = lastCompletedCluster ?: run {
            _status.update { it.copy(statusMessage = "请先写完一个字再标记佳作") }
            return
        }
        scope.launch(Dispatchers.IO) {
            datasetStore.appendSample(
                cluster = cluster,
                recognizedChar = cluster.recognizedChar,
                confidence = cluster.confidence,
                isGood = true
            )
            val (normal, good) = datasetStore.countSamples()
            _status.update {
                it.copy(
                    sampleCount = normal,
                    goodSampleCount = good,
                    statusMessage = "已将「${cluster.recognizedChar ?: "最近一字"}」加入佳作池"
                )
            }
        }
    }

    fun startTraining(kaiBlendAlpha: Float) {
        if (trainJob?.isActive == true) return
        trainJob = scope.launch(Dispatchers.Default) {
            _status.update { it.copy(statusMessage = "正在构建本地训练样本...") }

            val pairs = buildTrainingPairs(kaiBlendAlpha)
            if (pairs.size < 4) {
                _status.update {
                    it.copy(
                        trainProgress = null,
                        statusMessage = "样本不足（至少需要 4 笔），先多写几个字吧"
                    )
                }
                return@launch
            }

            val nextVersion = currentModelVersion + 1
            val currentModel = withContext(Dispatchers.IO) { datasetStore.loadActiveModel()?.first }
            val result = runCatching {
                trainer.train(
                    baseNet = currentModel,
                    pairs = pairs,
                    config = TrainConfig(epochs = 24, batchSize = 16),
                    nextModelVersion = nextVersion,
                    onProgress = { progress ->
                        _status.update { it.copy(trainProgress = progress) }
                    }
                )
            }.getOrNull() ?: run {
                _status.update {
                    it.copy(
                        trainProgress = null,
                        statusMessage = "训练已取消"
                    )
                }
                return@launch
            }

            withContext(Dispatchers.IO) {
                datasetStore.saveModelAtomic(result.trainedNet, nextVersion)
            }
            currentModelVersion = nextVersion
            refinerRuntime.loadModel(result.trainedNet)

            _status.update {
                it.copy(
                    modelVersion = nextVersion,
                    canRollback = datasetStore.canRollback(),
                    trainProgress = null,
                    lastTrainMetrics = result.metrics,
                    statusMessage = "训练完成 v$nextVersion · 验证Loss ${String.format(java.util.Locale.US, "%.4f", result.metrics.bestValLoss)} (${result.metrics.elapsedMs}ms)"
                )
            }
        }
    }

    fun stopTraining() {
        trainJob?.cancel()
        trainJob = null
    }

    fun rollbackModel() {
        scope.launch(Dispatchers.IO) {
            val rolled = datasetStore.rollbackModel()
            if (rolled != null) {
                refinerRuntime.loadModel(rolled.first)
                currentModelVersion = rolled.second
                _status.update {
                    it.copy(
                        modelVersion = rolled.second,
                        canRollback = datasetStore.canRollback(),
                        statusMessage = "已回滚至模型 v${rolled.second}"
                    )
                }
            } else {
                _status.update { it.copy(statusMessage = "没有可回滚的上一版模型") }
            }
        }
    }

    fun clearSamples() {
        scope.launch(Dispatchers.IO) {
            datasetStore.clearSamples()
            lastCompletedCluster = null
            _status.update {
                it.copy(
                    sampleCount = 0,
                    goodSampleCount = 0,
                    statusMessage = "已清空本地样本"
                )
            }
        }
    }

    fun exportSamplesIntent(): Intent? = datasetStore.exportSamplesIntent()

    fun release() {
        debounceJob?.cancel()
        trainJob?.cancel()
        controller.onPenStrokeCommitted = null
        recognizer.close()
    }

    private suspend fun buildTrainingPairs(kaiBlendAlpha: Float): List<TrainingPair> = withContext(Dispatchers.IO) {
        val goodChars = datasetStore.loadStoredStrokes(goodOnly = true)
        val allChars = if (goodChars.isNotEmpty()) goodChars else datasetStore.loadStoredStrokes(goodOnly = false)
        if (allChars.isEmpty()) return@withContext emptyList()

        val rng = Random(System.currentTimeMillis())
        val pairs = ArrayList<TrainingPair>(128)
        val useKaiRatio = kaiBlendAlpha.coerceIn(0f, 1f)

        for ((ch, strokes) in allChars) {
            val boundsList = strokes.map { StrokeBounds.ofPoints(it) }
            val charBounds = boundsList.reduce { a, b -> a.union(b) }
            val medians = if (!ch.isNullOrEmpty()) skeletonStore.lookup(ch) else null
            val kaiMorph = if (medians != null && useKaiRatio > 0.05f) {
                SkeletonMorphBeautifier.alignAndBlend(
                    userStrokes = strokes,
                    confidence = 1f,
                    templateMedians = medians,
                    kaiBlendAlpha = 1f,
                    characterBounds = charBounds
                )
            } else {
                null
            }

            for (i in strokes.indices) {
                val stroke = strokes[i]
                if (stroke.size < 2) continue

                if (kaiMorph != null && useKaiRatio > 0.05f) {
                    val targetStroke = kaiMorph.alignedTargetsWorld[i]
                    val blendedTarget = StrokeFeatureEncoder.resampleFixedCount(stroke, targetStroke.size).mapIndexed { idx, pt ->
                        val tPt = targetStroke[idx]
                        com.markflow.app.domain.model.Vec2(
                            x = pt.pos.x + (tPt.x - pt.pos.x) * useKaiRatio,
                            y = pt.pos.y + (tPt.y - pt.pos.y) * useKaiRatio
                        )
                    }
                    StrokeFeatureEncoder.buildTargetPair(stroke, blendedTarget)?.let { pairs.add(it) }
                }

                // Always add Self-Neat augmented pairs to suppress tremor and preserve personal style.
                val selfRepeats = if (goodChars.isNotEmpty()) 2 else 1
                repeat(selfRepeats) {
                    StrokeFeatureEncoder.buildSelfNeatPair(stroke, rng)?.let { pairs.add(it) }
                }
            }
            if (pairs.size >= 240) break
        }
        pairs
    }
}

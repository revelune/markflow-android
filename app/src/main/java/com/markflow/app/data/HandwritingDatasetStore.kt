package com.markflow.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.markflow.app.domain.handwriting.CharCluster
import com.markflow.app.domain.handwriting.HanziSkeletonStore
import com.markflow.app.domain.handwriting.StrokeFeatureEncoder
import com.markflow.app.domain.handwriting.TrainingPair
import com.markflow.app.domain.handwriting.TrainingSampleSource
import com.markflow.app.domain.handwriting.train.ResidualStrokeNet
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Local-only privacy sandbox storage under filesDir/handwriting/ for user stroke samples,
 * good-character annotations, atomic model checkpoints (.mfwt), and JSONL export.
 */
class HandwritingDatasetStore(
    private val context: Context
) {
    private val rootDir = File(context.filesDir, "handwriting").apply { mkdirs() }
    private val samplesFile = File(rootDir, "samples.jsonl")
    private val goodSamplesFile = File(rootDir, "good_samples.jsonl")
    private val modelsDir = File(rootDir, "models").apply { mkdirs() }
    private val activeModelFile = File(modelsDir, "refiner_active.mfwt")
    private val prevModelFile = File(modelsDir, "refiner_prev.mfwt")
    private val metaFile = File(modelsDir, "model_meta.json")

    fun loadSkeletonStore(): HanziSkeletonStore {
        return runCatching {
            context.assets.open("hanzi_medians.bin").use { stream ->
                val bytes = stream.readBytes()
                HanziSkeletonStore.fromBytes(bytes) ?: HanziSkeletonStore.empty()
            }
        }.getOrDefault(HanziSkeletonStore.empty())
    }

    @Synchronized
    fun appendSample(
        cluster: CharCluster,
        recognizedChar: String? = null,
        confidence: Float = 0f,
        isGood: Boolean = false
    ) {
        val obj = JSONObject().apply {
            put("id", cluster.id)
            put("ts", cluster.createdAtMs)
            put("char", recognizedChar ?: "")
            put("conf", confidence.toDouble())
            put("good", isGood)
            val strokesArr = JSONArray()
            for (stroke in cluster.strokes) {
                val ptsArr = JSONArray()
                for (pt in stroke.points) {
                    val pair = JSONArray()
                    pair.put(pt.pos.x.toDouble())
                    pair.put(pt.pos.y.toDouble())
                    pair.put(pt.widthFactor.toDouble())
                    ptsArr.put(pair)
                }
                strokesArr.put(ptsArr)
            }
            put("strokes", strokesArr)
        }
        val targetFile = if (isGood) goodSamplesFile else samplesFile
        targetFile.appendText(obj.toString() + "\n", Charsets.UTF_8)
        trimIfTooLarge(targetFile, maxLines = 400)
    }

    @Synchronized
    fun countSamples(): Pair<Int, Int> {
        val normal = if (samplesFile.exists()) samplesFile.useLines { it.count { l -> l.isNotBlank() } } else 0
        val good = if (goodSamplesFile.exists()) goodSamplesFile.useLines { it.count { l -> l.isNotBlank() } } else 0
        return normal to good
    }

    @Synchronized
    fun loadStoredStrokes(goodOnly: Boolean = false): List<Pair<String?, List<List<StrokePoint>>>> {
        val files = if (goodOnly) listOf(goodSamplesFile) else listOf(goodSamplesFile, samplesFile)
        val out = ArrayList<Pair<String?, List<List<StrokePoint>>>>()
        for (file in files) {
            if (!file.exists()) continue
            runCatching {
                file.forEachLine(Charsets.UTF_8) { line ->
                    if (line.isBlank()) return@forEachLine
                    val obj = JSONObject(line)
                    val ch = obj.optString("char", "").ifEmpty { null }
                    val strokesArr = obj.optJSONArray("strokes") ?: return@forEachLine
                    val strokeList = ArrayList<List<StrokePoint>>(strokesArr.length())
                    for (s in 0 until strokesArr.length()) {
                        val ptsArr = strokesArr.optJSONArray(s) ?: continue
                        val pts = ArrayList<StrokePoint>(ptsArr.length())
                        for (p in 0 until ptsArr.length()) {
                            val triple = ptsArr.optJSONArray(p) ?: continue
                            if (triple.length() >= 2) {
                                pts.add(
                                    StrokePoint(
                                        pos = Vec2(triple.getDouble(0).toFloat(), triple.getDouble(1).toFloat()),
                                        widthFactor = if (triple.length() >= 3) triple.getDouble(2).toFloat() else 1f
                                    )
                                )
                            }
                        }
                        if (pts.size >= 2) strokeList.add(pts)
                    }
                    if (strokeList.isNotEmpty()) out.add(ch to strokeList)
                }
            }
        }
        return out
    }

    @Synchronized
    fun saveModelAtomic(net: ResidualStrokeNet, version: Int) {
        if (activeModelFile.exists()) {
            activeModelFile.copyTo(prevModelFile, overwrite = true)
        }
        val tmp = File(modelsDir, "refiner_active.tmp")
        FileOutputStream(tmp).use { it.write(net.toBytes()) }
        if (!tmp.renameTo(activeModelFile)) {
            tmp.copyTo(activeModelFile, overwrite = true)
            tmp.delete()
        }
        val meta = JSONObject().put("version", version)
        metaFile.writeText(meta.toString(), Charsets.UTF_8)
    }

    @Synchronized
    fun loadActiveModel(): Pair<ResidualStrokeNet, Int>? {
        if (!activeModelFile.exists()) return null
        val net = runCatching { ResidualStrokeNet.fromBytes(activeModelFile.readBytes()) }.getOrNull()
            ?: return null
        val version = runCatching {
            if (metaFile.exists()) JSONObject(metaFile.readText(Charsets.UTF_8)).optInt("version", 1) else 1
        }.getOrDefault(1)
        return net to version
    }

    @Synchronized
    fun canRollback(): Boolean = prevModelFile.exists()

    @Synchronized
    fun rollbackModel(): Pair<ResidualStrokeNet, Int>? {
        if (!prevModelFile.exists()) return null
        val prevBytes = runCatching { prevModelFile.readBytes() }.getOrNull() ?: return null
        val net = ResidualStrokeNet.fromBytes(prevBytes) ?: return null
        prevModelFile.copyTo(activeModelFile, overwrite = true)
        prevModelFile.delete()
        val nextVersion = runCatching {
            if (metaFile.exists()) (JSONObject(metaFile.readText(Charsets.UTF_8)).optInt("version", 1) - 1).coerceAtLeast(1) else 1
        }.getOrDefault(1)
        metaFile.writeText(JSONObject().put("version", nextVersion).toString(), Charsets.UTF_8)
        return net to nextVersion
    }

    @Synchronized
    fun clearSamples() {
        samplesFile.delete()
        goodSamplesFile.delete()
    }

    @Synchronized
    fun exportSamplesIntent(): Intent? {
        if (!samplesFile.exists() && !goodSamplesFile.exists()) return null
        return runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, "markflow_handwriting_samples.jsonl")
            FileOutputStream(outFile).use { out ->
                if (goodSamplesFile.exists()) goodSamplesFile.inputStream().use { it.copyTo(out) }
                if (samplesFile.exists()) samplesFile.inputStream().use { it.copyTo(out) }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            Intent(Intent.ACTION_SEND).apply {
                type = "application/jsonl"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private fun trimIfTooLarge(file: File, maxLines: Int) {
        runCatching {
            val lines = file.readLines(Charsets.UTF_8)
            if (lines.size > maxLines) {
                file.writeText(lines.takeLast(maxLines).joinToString("\n") + "\n", Charsets.UTF_8)
            }
        }
    }
}

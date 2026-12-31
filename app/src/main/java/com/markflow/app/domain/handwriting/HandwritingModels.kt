package com.markflow.app.domain.handwriting

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2

enum class HandwritingStyleMode(val label: String) {
    RAW("原笔"),
    SMOOTH("美字"),
    AI_HYBRID("AI")
}

enum class InferenceBackend(val label: String) {
    CPU_XNNPACK("CPU"),
    QNN_HTP_V73_OPTIONAL("NPU")
}

enum class TrainingSampleSource {
    SELF_NEAT,
    KAI_TEMPLATE
}

data class StrokeBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(0f)
    val height: Float get() = (maxY - minY).coerceAtLeast(0f)
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f

    fun union(other: StrokeBounds): StrokeBounds = StrokeBounds(
        minX = minOf(minX, other.minX),
        minY = minOf(minY, other.minY),
        maxX = maxOf(maxX, other.maxX),
        maxY = maxOf(maxY, other.maxY)
    )

    fun expandedBy(margin: Float): StrokeBounds = StrokeBounds(
        minX = minX - margin,
        minY = minY - margin,
        maxX = maxX + margin,
        maxY = maxY + margin
    )

    fun intersects(other: StrokeBounds): Boolean {
        return !(maxX < other.minX || other.maxX < minX || maxY < other.minY || other.maxY < minY)
    }

    companion object {
        fun ofPoints(points: List<StrokePoint>): StrokeBounds {
            if (points.isEmpty()) return StrokeBounds(0f, 0f, 0f, 0f)
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (pt in points) {
                if (pt.pos.x < minX) minX = pt.pos.x
                if (pt.pos.y < minY) minY = pt.pos.y
                if (pt.pos.x > maxX) maxX = pt.pos.x
                if (pt.pos.y > maxY) maxY = pt.pos.y
            }
            return StrokeBounds(minX, minY, maxX, maxY)
        }

        fun ofVecs(points: List<Vec2>): StrokeBounds {
            if (points.isEmpty()) return StrokeBounds(0f, 0f, 0f, 0f)
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (p in points) {
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
            return StrokeBounds(minX, minY, maxX, maxY)
        }
    }
}

data class CapturedStroke(
    val elementId: Long,
    val points: List<StrokePoint>,
    val bounds: StrokeBounds,
    val createdAtMs: Long
)

data class CharCluster(
    val id: Long,
    val strokes: List<CapturedStroke>,
    val bounds: StrokeBounds,
    val createdAtMs: Long,
    val recognizedChar: String? = null,
    val confidence: Float = 0f,
    val isApprovedGood: Boolean = false
)

data class RecognitionCandidate(
    val text: String,
    val confidence: Float
)

data class OchwproInputTensor(
    val features: FloatArray,
    val mask: BooleanArray,
    val seqLen: Int
)

data class NormalizedStrokeEncoding(
    val features: FloatArray,
    val baseCoords: FloatArray,
    val baseWidths: FloatArray,
    val cornerMask: BooleanArray,
    val centerX: Float,
    val centerY: Float,
    val scale: Float,
    val resampledPoints: List<StrokePoint>
)

data class TrainingPair(
    val features: FloatArray,
    val baseCoords: FloatArray,
    val targetDeltas: FloatArray,
    val cornerMask: BooleanArray,
    val source: TrainingSampleSource
)

data class TrainProgress(
    val epoch: Int,
    val totalEpochs: Int,
    val trainLoss: Float,
    val valLoss: Float,
    val elapsedMs: Long,
    val isRunning: Boolean
)

data class TrainMetrics(
    val epochsRun: Int,
    val finalTrainLoss: Float,
    val bestValLoss: Float,
    val sampleCount: Int,
    val elapsedMs: Long,
    val modelVersion: Int,
    val lossHistory: List<Float>
)

data class HandwritingAiStatus(
    val isModelLoaded: Boolean = false,
    val activeBackendLabel: String = "CPU",
    val skeletonCount: Int = 0,
    val sampleCount: Int = 0,
    val goodSampleCount: Int = 0,
    val modelVersion: Int = 0,
    val canRollback: Boolean = false,
    val lastRecognizedChar: String? = null,
    val lastRecognizedConfidence: Float = 0f,
    val lastCandidates: List<RecognitionCandidate> = emptyList(),
    val trainProgress: TrainProgress? = null,
    val lastTrainMetrics: TrainMetrics? = null,
    val statusMessage: String? = null
)

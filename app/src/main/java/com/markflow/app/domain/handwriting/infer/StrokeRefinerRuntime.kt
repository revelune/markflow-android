package com.markflow.app.domain.handwriting.infer

import com.markflow.app.domain.handwriting.StrokeFeatureEncoder
import com.markflow.app.domain.handwriting.train.ResidualStrokeNet
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import java.util.concurrent.atomic.AtomicReference

/**
 * Decoupled read-only inference runtime for the personalized ResidualStrokeNet.
 * Hot-swaps checkpoints via AtomicReference so background training never blocks drawing.
 */
class StrokeRefinerRuntime {

    private val activeModel = AtomicReference<ResidualStrokeNet?>(null)
    private val localActivations = ThreadLocal.withInitial { ResidualStrokeNet.Activations() }

    val hasModel: Boolean
        get() = activeModel.get() != null

    fun loadModel(net: ResidualStrokeNet?) {
        activeModel.set(net?.cloneNet())
    }

    fun loadFromBytes(bytes: ByteArray): Boolean {
        val loaded = ResidualStrokeNet.fromBytes(bytes) ?: return false
        activeModel.set(loaded)
        return true
    }

    fun refine(
        points: List<StrokePoint>,
        strength: Float = 1f
    ): List<StrokePoint> {
        val net = activeModel.get() ?: return points
        if (points.size < 2 || strength <= 0.01f) return points

        val enc = StrokeFeatureEncoder.encodeSingleStroke(points, ResidualStrokeNet.SEQ_LEN)
        val activations = localActivations.get() ?: ResidualStrokeNet.Activations()
        val deltas = net.forward(enc.features, activations)
        val clampedStrength = strength.coerceIn(0f, 1.25f)

        val out = ArrayList<StrokePoint>(ResidualStrokeNet.SEQ_LEN)
        for (i in 0 until ResidualStrokeNet.SEQ_LEN) {
            val nx = enc.baseCoords[i * 2] + deltas[i * 3] * clampedStrength
            val ny = enc.baseCoords[i * 2 + 1] + deltas[i * 3 + 1] * clampedStrength
            val nw = (enc.baseWidths[i] + deltas[i * 3 + 2] * clampedStrength).coerceIn(0.54f, 1.16f)
            out.add(
                StrokePoint(
                    pos = Vec2(
                        x = enc.centerX + nx * enc.scale,
                        y = enc.centerY + ny * enc.scale
                    ),
                    widthFactor = nw
                )
            )
        }
        return out
    }
}

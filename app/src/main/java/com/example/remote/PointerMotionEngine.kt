package com.example.remote

import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

data class PointerDelta(
    val dx: Int,
    val dy: Int
)

/**
 * Velocity-accelerated, latency-adaptive trackpad motion processor.
 * Accumulates sub-pixel remainders so slow drags stay 1px-accurate while
 * fast swipes smoothly cover large Windows monitors.
 */
class PointerMotionEngine {
    private var remX = 0f
    private var remY = 0f
    private var smoothX = 0f
    private var smoothY = 0f

    fun reset() {
        remX = 0f
        remY = 0f
        smoothX = 0f
        smoothY = 0f
    }

    fun processDelta(
        rawDxPx: Float,
        rawDyPx: Float,
        dtMs: Long,
        sensitivity: Float,
        rttLatencyMs: Long?
    ): PointerDelta {
        val safeDt = dtMs.coerceIn(4L, 120L).toFloat()
        val distance = hypot(rawDxPx, rawDyPx)
        if (distance < 0.05f) return PointerDelta(0, 0)

        // Velocity in px/ms -> smooth power acceleration curve
        val velocity = distance / safeDt
        val accelGain = when {
            velocity < 0.35f -> 0.72f
            velocity < 1.5f -> 0.72f + (velocity - 0.35f) * 0.75f
            else -> (1.58f + (velocity - 1.5f).pow(0.85f) * 0.65f).coerceAtMost(3.4f)
        }

        // Adapt smoothing slightly when network RTT rises so cursor never stutters
        val alpha = when {
            rttLatencyMs == null || rttLatencyMs <= 12L -> 0.85f
            rttLatencyMs <= 35L -> 0.72f
            else -> 0.58f
        }

        val scaledX = rawDxPx * sensitivity * accelGain
        val scaledY = rawDyPx * sensitivity * accelGain

        smoothX = smoothX * (1f - alpha) + scaledX * alpha
        smoothY = smoothY * (1f - alpha) + scaledY * alpha

        val totalX = smoothX + remX
        val totalY = smoothY + remY

        val outX = totalX.roundToInt()
        val outY = totalY.roundToInt()

        remX = totalX - outX
        remY = totalY - outY

        return PointerDelta(outX, outY)
    }
}

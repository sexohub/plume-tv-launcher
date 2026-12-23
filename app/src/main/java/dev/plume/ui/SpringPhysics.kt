package dev.plume.ui

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure Material Glass fluid motion engine ported from MaterialGlass-main/docs/motion.md.
 * Zero external dependencies so it runs cleanly on minSdk 26 Framework Views and JVM unit tests.
 */
internal object MaterialMotion {
    /** Uniform press/focus growth (1.12x from center). */
    const val PRESS_SCALE = 1.12f

    /** Actor (focused/pressed piece): responsive spatial spring. */
    const val ACTOR_STIFFNESS = 220f
    const val ACTOR_DAMPING = 0.72f

    /** Reactor (neighboring pieces): softer, bouncier spring so gaps squeeze then shove clear. */
    const val REACTOR_STIFFNESS = 60f
    const val REACTOR_DAMPING = 0.45f

    /** Fast spatial spring for corner-radius morphing. */
    const val CORNER_STIFFNESS = 380f
    const val CORNER_DAMPING = 0.80f

    /** Expansion spring going out (low bounce, calm slow stiffness). */
    const val EXPAND_STIFFNESS = 140f
    const val EXPAND_DAMPING = 0.62f

    /** Collapse spring coming in (no bounce, calm slow stiffness). */
    const val COLLAPSE_STIFFNESS = 165f
    const val COLLAPSE_DAMPING = 0.96f

    /** Maximum liquid travel merge radius in dp (peaks mid-flight, strictly 0 at rest). */
    const val TRAVEL_MERGE_MAX_DP = 60f

    /** Quick taps still play 75% of the press before springing back. */
    const val PRESS_RELEASE_THRESHOLD = 0.75f

    /** Stagger delay between siblings in ms. */
    const val STAGGER_MS = 40L

    val ACTOR_SPRING = SpringConfig(ACTOR_STIFFNESS, ACTOR_DAMPING, 0.0005f)
    val REACTOR_SPRING = SpringConfig(REACTOR_STIFFNESS, REACTOR_DAMPING, 0.0005f)
    val CORNER_SPRING = SpringConfig(CORNER_STIFFNESS, CORNER_DAMPING, 0.01f)
    val EXPAND_SPRING = SpringConfig(EXPAND_STIFFNESS, EXPAND_DAMPING, 0.0005f)
    val COLLAPSE_SPRING = SpringConfig(COLLAPSE_STIFFNESS, COLLAPSE_DAMPING, 0.0005f)
}

internal data class SpringConfig(val stiffness: Float, val damping: Float, val epsilon: Float = 0.001f)

internal data class SpringState(var value: Float = 0f, var velocity: Float = 0f) {
    /**
     * Advances the damped harmonic oscillator by [dtSeconds] (clamped to <= 50 ms) using 2 substeps.
     * Returns true while still moving, false once settled cleanly on [target].
     */
    fun step(target: Float, config: SpringConfig, dtSeconds: Float): Boolean {
        val clampedDt = dtSeconds.coerceIn(0f, 0.05f)
        if (clampedDt == 0f) return abs(target - value) > config.epsilon || abs(velocity) > config.epsilon
        val h = clampedDt / 2f
        val c = 2f * config.damping * sqrt(config.stiffness)
        repeat(2) {
            val force = (target - value) * config.stiffness - velocity * c
            velocity += force * h
            value += velocity * h
        }
        val settled = abs(target - value) <= config.epsilon && abs(velocity) <= config.epsilon
        if (settled) {
            value = target
            velocity = 0f
            return false
        }
        return true
    }
}

/**
 * Gooey in motion, crisp at rest:
 * merge = maxMergeDp * 4t(1 - t), peaking at t = 0.5 and strictly 0 at both ends.
 */
internal fun travelMergeDp(progress: Float, maxMergeDp: Float = MaterialMotion.TRAVEL_MERGE_MAX_DP): Float {
    val t = progress.coerceIn(0f, 1f)
    return maxMergeDp * 4f * t * (1f - t)
}

internal data class ExpansionPhases(
    val contentAlpha: Float,
    val widen: Float,
    val shrink: Float,
    val travel: Float,
)

/** Choreographs all sub-phases of an expanding glass piece (such as Cue) from one spring driver. */
internal fun choreographExpansion(expansion: Float): ExpansionPhases {
    val e = expansion.coerceIn(0f, 1f)
    val collapse = 1f - e
    return ExpansionPhases(
        contentAlpha = when {
            e >= 1f -> 1f
            e <= 0.8f -> 0f
            else -> (1f - collapse / 0.2f).coerceIn(0f, 1f)
        },
        widen = when {
            e >= 1f -> 1f
            e <= 0.6f -> 0f
            else -> ((e - 0.6f) / 0.4f).coerceIn(0f, 1f)
        },
        shrink = when {
            e <= 0f -> 1f
            collapse <= 0.35f -> 0f
            else -> ((collapse - 0.35f) / 0.65f).coerceIn(0f, 1f)
        },
        travel = (4f * e * collapse).coerceIn(0f, 1f),
    )
}

/** Pressed corner radius in dp matching Material Glass's anchors (32→8, 40→12, 56→16, 96→20, 136→24). */
internal fun materialPressedCornerDp(heightDp: Float): Float {
    val anchors = arrayOf(
        32f to 8f,
        40f to 12f,
        56f to 16f,
        96f to 20f,
        136f to 24f,
    )
    if (heightDp <= anchors.first().first) return anchors.first().second
    if (heightDp >= anchors.last().first) return anchors.last().second
    for (i in 0 until anchors.size - 1) {
        val lo = anchors[i]
        val hi = anchors[i + 1]
        if (heightDp <= hi.first) {
            val t = (heightDp - lo.first) / (hi.first - lo.first)
            return lo.second + (hi.second - lo.second) * t
        }
    }
    return anchors.last().second
}

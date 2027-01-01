package dev.plume.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.os.SystemClock
import android.view.View
import java.util.WeakHashMap

/**
 * Clock-driven float tween backed by [View.postOnAnimation] and [SystemClock.uptimeMillis].
 * Unlike [ValueAnimator], this still runs when Android's animator duration scale is 0.
 */
internal class ClockTween(private val host: View) {
    var isRunning = false
        private set
    private var task: Runnable? = null

    fun cancel() {
        task?.let { host.removeCallbacks(it) }
        task = null
        isRunning = false
    }

    fun start(
        from: Float,
        to: Float,
        durationMs: Long,
        startDelayMs: Long = 0L,
        interpolator: TimeInterpolator? = null,
        onUpdate: (Float) -> Unit,
        onEnd: (() -> Unit)? = null,
    ) {
        cancel()
        if (durationMs <= 0L) {
            onUpdate(to)
            onEnd?.invoke()
            return
        }
        val startAt = SystemClock.uptimeMillis() + maxOf(0L, startDelayMs)
        isRunning = true
        lateinit var step: Runnable
        step = Runnable {
            if (!isRunning || task !== step) return@Runnable
            val elapsed = SystemClock.uptimeMillis() - startAt
            if (elapsed < 0L) {
                host.postOnAnimation(step)
                return@Runnable
            }
            val raw = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val f = interpolator?.getInterpolation(raw) ?: raw
            onUpdate(from + (to - from) * f)
            if (raw >= 1f) {
                task = null
                isRunning = false
                onEnd?.invoke()
            } else {
                host.postOnAnimation(step)
            }
        }
        task = step
        host.postOnAnimation(step)
    }
}

private val activeTweens = WeakHashMap<View, ClockTween>()

internal fun View.cancelTween() {
    animate().cancel()
    activeTweens.remove(this)?.cancel()
}

/**
 * Animates common view properties while respecting Plume's animation toggle ([animate]) and
 * optional override ([force]) when system animations are disabled.
 */
internal fun View.runTween(
    animate: Boolean,
    force: Boolean,
    durationMs: Long,
    startDelayMs: Long = 0L,
    interpolator: TimeInterpolator? = null,
    alpha: Float? = null,
    scaleX: Float? = null,
    scaleY: Float? = null,
    translationX: Float? = null,
    translationY: Float? = null,
    translationZ: Float? = null,
    onEnd: (() -> Unit)? = null,
) {
    cancelTween()
    if (!animate || durationMs <= 0L) {
        if (alpha != null) this.alpha = alpha
        if (scaleX != null) this.scaleX = scaleX
        if (scaleY != null) this.scaleY = scaleY
        if (translationX != null) this.translationX = translationX
        if (translationY != null) this.translationY = translationY
        if (translationZ != null) this.translationZ = translationZ
        onEnd?.invoke()
        return
    }
    if (ValueAnimator.areAnimatorsEnabled()) {
        val vpa = animate().setStartDelay(startDelayMs).setDuration(durationMs)
        if (interpolator != null) vpa.setInterpolator(interpolator)
        if (alpha != null) vpa.alpha(alpha)
        if (scaleX != null) vpa.scaleX(scaleX)
        if (scaleY != null) vpa.scaleY(scaleY)
        if (translationX != null) vpa.translationX(translationX)
        if (translationY != null) vpa.translationY(translationY)
        if (translationZ != null) vpa.translationZ(translationZ)
        vpa.withEndAction { onEnd?.invoke() }.start()
        return
    }
    if (!force) {
        if (alpha != null) this.alpha = alpha
        if (scaleX != null) this.scaleX = scaleX
        if (scaleY != null) this.scaleY = scaleY
        if (translationX != null) this.translationX = translationX
        if (translationY != null) this.translationY = translationY
        if (translationZ != null) this.translationZ = translationZ
        onEnd?.invoke()
        return
    }
    val fromA = this.alpha
    val fromSx = this.scaleX
    val fromSy = this.scaleY
    val fromTx = this.translationX
    val fromTy = this.translationY
    val fromTz = this.translationZ
    val tween = ClockTween(this)
    activeTweens[this] = tween
    tween.start(
        from = 0f,
        to = 1f,
        durationMs = durationMs,
        startDelayMs = startDelayMs,
        interpolator = interpolator,
        onUpdate = { f ->
            if (alpha != null) this.alpha = fromA + (alpha - fromA) * f
            if (scaleX != null) this.scaleX = fromSx + (scaleX - fromSx) * f
            if (scaleY != null) this.scaleY = fromSy + (scaleY - fromSy) * f
            if (translationX != null) this.translationX = fromTx + (translationX - fromTx) * f
            if (translationY != null) this.translationY = fromTy + (translationY - fromTy) * f
            if (translationZ != null) this.translationZ = fromTz + (translationZ - fromTz) * f
        },
        onEnd = {
            if (activeTweens[this] === tween) activeTweens.remove(this)
            onEnd?.invoke()
        },
    )
}

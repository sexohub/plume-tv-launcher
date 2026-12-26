package dev.plume.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.HorizontalScrollView

/**
 * A row that scrolls by whole items: when focus moves past an edge, the focused item lands flush with
 * that edge of the padded area, so the row always shows full tiles and never half-cut ones. The items
 * sit on a fixed grid that exactly fills the area, so aligning one edge aligns them all.
 *
 * The row runs its own clock-driven glide. HorizontalScrollView jumps with no motion when steps come less than
 * 250 ms apart, which is every step of a held key, and ValueAnimator skips when system animations are off.
 * Here each step moves the glide's end and the row keeps moving from where it is, so a held key gives one smooth run.
 */
class SnapScrollView(context: Context, attrs: AttributeSet?) : HorizontalScrollView(context, attrs) {
    private var gliding = false
    private var glideRunning = false
    private var glideStartNs = 0L
    private var glideFrom = 0
    private val glideInterpolator = DecelerateInterpolator()
    private val glideStep = object : Runnable {
        override fun run() {
            glideRunning = false
            if (!isAttachedToWindow) return
            val t = ((SystemClock.elapsedRealtimeNanos() - glideStartNs) / GLIDE_DURATION_NS).coerceIn(0f, 1f)
            val x = glideFrom + ((target - glideFrom) * glideInterpolator.getInterpolation(t)).toInt()
            gliding = true
            scrollTo(x, scrollY)
            gliding = false
            if (t < 1f) {
                glideRunning = true
                postOnAnimation(this)
            }
        }
    }
    private var target = 0
    /** False when the content places itself (the Continue Watching carousel centres its selection): focus does not scroll. */
    var follow = true
    /** True when Plume's Always animate override is on, allowing smooth gliding even at system animator scale 0. */
    var forceAnimations = false

    init {
        // Clip to our own bounds. The parent can't do it: it leaves clipping off so other views can lift.
        outlineProvider = ViewOutlineProvider.BOUNDS
        clipToOutline = true
        clipChildren = false // or the row inside clips the first tile's focus lift to its own edge
    }

    // HorizontalScrollView asks this before every focus scroll. We do the scroll and tell it 0, so its own
    // scroller (and its instant jump) never runs.
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        if (!follow) return 0
        val from = if (glideRunning) target else scrollX
        val d = snapDelta(rect.left, rect.right, from, paddingLeft, width - paddingLeft - paddingRight)
        if (d != 0) glideTo(from + d)
        return 0
    }

    // HorizontalScrollView moves focus only to an item within this distance of what's on screen, and drops it
    // otherwise. On a held key the glide runs a few items behind focus (Continue watching cards are wide), so
    // allow the whole row: the next item is always one step away.
    override fun getMaxScrollAmount() = maxOf(width, getChildAt(0)?.width ?: 0)

    private fun cancelGlide() {
        if (glideRunning) {
            removeCallbacks(glideStep)
            glideRunning = false
        }
    }

    private fun glideTo(x: Int) {
        val max = maxOf(0, (getChildAt(0)?.width ?: 0) - (width - paddingLeft - paddingRight))
        target = x.coerceIn(0, max)
        if (!isLaidOut || (!forceAnimations && !ValueAnimator.areAnimatorsEnabled())) {
            cancelGlide()
            scrollTo(target, scrollY)
            return
        }
        glideFrom = scrollX
        glideStartNs = SystemClock.elapsedRealtimeNanos()
        if (!glideRunning) {
            glideRunning = true
            postOnAnimation(glideStep)
        }
    }

    // Any other scroll (a reset to the start) wins over the glide. A layout calls scrollTo with the place we're
    // already at (Continue watching adds cards as focus moves on); that must not stop the glide, or the row
    // stalls while focus walks off screen.
    override fun scrollTo(x: Int, y: Int) {
        if (!gliding && glideRunning && (x != scrollX || y != scrollY)) cancelGlide()
        super.scrollTo(x, y)
    }

    override fun onDetachedFromWindow() {
        cancelGlide()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val GLIDE_DURATION_NS = 150_000_000f
    }

    companion object {
        /** How far a row scrolled to [at] must move so [left]..[right] fits its padded area of width [inner]. */
        fun snapDelta(left: Int, right: Int, at: Int, padLeft: Int, inner: Int): Int {
            val l = at + padLeft
            val r = l + inner
            return when {
                left < l -> left - l
                // Taller than the viewport (a layout pass mid-rebuild): show its start, as ScrollView does.
                right > r -> if (right - left > inner) left - l else right - r
                else -> 0
            }
        }
    }
}

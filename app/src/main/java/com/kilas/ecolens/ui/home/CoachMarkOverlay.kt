package com.kilas.ecolens.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kilas.ecolens.databinding.ViewCoachMarkBinding

/**
 * Full-window overlay that dims the screen, leaves the highlighted view visible and shows
 * a card explaining it.
 *
 * The card is made of ordinary views, so it wraps text in any language, mirrors in RTL,
 * follows the system font size and can be read by TalkBack. It is always kept inside the
 * visible area: below the target if it fits, otherwise above, otherwise at the bottom.
 */
@SuppressLint("ViewConstructor")
class CoachMarkOverlay(
    context: Context,
    /** Window-space rect of the element being highlighted. */
    private val targetRect: RectF
) : FrameLayout(context) {

    val card: ViewCoachMarkBinding =
        ViewCoachMarkBinding.inflate(LayoutInflater.from(context), this, true)

    private val density = resources.displayMetrics.density
    private val margin = (16 * density).toInt()
    private val maxCardWidth = (420 * density).toInt()
    private val spotlightPadding = 8 * density
    private val spotlightRadius = 24 * density

    private val scrimPath = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val spotlight = RectF()

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC000000")
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#B4FFFFFF")
        strokeWidth = 3 * density
    }

    init {
        setWillNotDraw(false)
        // Block touches to the screen underneath
        isClickable = true
        isFocusable = true
    }

    private fun safeInsets(): Insets =
        ViewCompat.getRootWindowInsets(this)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        ) ?: Insets.NONE

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)

        val insets = safeInsets()
        val availableWidth = (width - insets.left - insets.right - 2 * margin).coerceAtLeast(0)
        val availableHeight = (height - insets.top - insets.bottom - 2 * margin).coerceAtLeast(0)
        card.root.measure(
            MeasureSpec.makeMeasureSpec(minOf(availableWidth, maxCardWidth), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(availableHeight, MeasureSpec.AT_MOST)
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val insets = safeInsets()
        updateSpotlight()

        val cardWidth = card.root.measuredWidth
        val cardHeight = card.root.measuredHeight
        val minTop = insets.top + margin
        val maxTop = maxOf(minTop, height - insets.bottom - margin - cardHeight)
        val below = spotlight.bottom.toInt() + margin
        val above = spotlight.top.toInt() - margin - cardHeight
        val cardTop = when {
            below <= maxTop -> maxOf(below, minTop)
            above >= minTop -> above
            else -> maxTop
        }
        val cardLeft = insets.left + (width - insets.left - insets.right - cardWidth) / 2
        card.root.layout(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight)
    }

    private fun updateSpotlight() {
        val edge = ringPaint.strokeWidth
        spotlight.set(
            (targetRect.left - spotlightPadding).coerceAtLeast(edge),
            targetRect.top - spotlightPadding,
            (targetRect.right + spotlightPadding).coerceAtMost(width - edge),
            targetRect.bottom + spotlightPadding
        )
        scrimPath.reset()
        scrimPath.fillType = Path.FillType.EVEN_ODD
        scrimPath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        scrimPath.addRoundRect(spotlight, spotlightRadius, spotlightRadius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(scrimPath, scrimPaint)
        canvas.drawRoundRect(spotlight, spotlightRadius, spotlightRadius, ringPaint)
    }
}

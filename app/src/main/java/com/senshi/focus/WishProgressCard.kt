package com.senshi.focus

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout

class WishProgressCard @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private val density = resources.displayMetrics.density
    private val cornerRadius = 22f * density
    private val bounds = RectF()
    private val clipPath = Path()
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.line)
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private var progress = 0f

    init {
        setWillNotDraw(false)
    }

    fun setProgress(value: Float, color: Int) {
        progress = value.coerceIn(0f, 1f)
        progressPaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        bounds.set(1f, 1f, width - 1f, height - 1f)
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, basePaint)
        clipPath.reset()
        clipPath.addRoundRect(bounds, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(0f, 0f, width * progress, height.toFloat(), progressPaint)
        canvas.restore()
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, borderPaint)
    }
}

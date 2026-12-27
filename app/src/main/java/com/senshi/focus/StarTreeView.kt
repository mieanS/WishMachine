package com.senshi.focus

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** A two-pass illustration: gray tree underneath, color revealed from bottom to top. */
class StarTreeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val grayscale = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    private var definition = TreeCatalog.trees.first()
    private var fraction = 0f

    fun setTree(tree: TreeDefinition, progress: Float) {
        definition = tree
        fraction = progress.coerceIn(0f, 1f)
        contentDescription = "${tree.name}，已点亮 ${(fraction * 100).toInt()}%"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        drawTree(canvas, true)
        if (fraction > 0f) {
            canvas.save()
            canvas.clipRect(Rect(0, (height * (1f - fraction)).toInt(), width, height))
            drawTree(canvas, false)
            canvas.restore()
        }
    }

    private fun drawTree(canvas: Canvas, gray: Boolean) {
        canvas.save()
        val scale = min(width, height) / 240f
        canvas.translate((width - 240f * scale) / 2f, (height - 240f * scale) / 2f)
        canvas.scale(scale, scale)
        paint.colorFilter = if (gray) grayscale else null
        paint.style = Paint.Style.FILL
        paint.color = if (gray) Color.parseColor("#D5D7CE") else Color.parseColor("#E4EBD9")
        canvas.drawOval(44f, 203f, 197f, 220f, paint)

        paint.color = Color.parseColor("#967253")
        path.reset()
        path.moveTo(108f, 122f)
        path.lineTo(133f, 122f)
        path.lineTo(137f, 209f)
        path.quadTo(120f, 216f, 104f, 209f)
        path.close()
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(119f, 161f, 91f, 136f, paint)
        canvas.drawLine(123f, 150f, 151f, 128f, paint)
        paint.style = Paint.Style.FILL

        val leaf = Color.parseColor(definition.leafColor)
        val lightLeaf = blend(leaf, Color.WHITE, 0.18f)
        paint.color = leaf
        when (definition.variant % 4) {
            0 -> roundTree(canvas, leaf, lightLeaf)
            1 -> coniferTree(canvas, leaf, lightLeaf)
            2 -> heartTree(canvas, lightLeaf)
            else -> umbrellaTree(canvas, lightLeaf)
        }
        drawDecorations(canvas)
        canvas.restore()
        paint.colorFilter = null
    }

    private fun roundTree(canvas: Canvas, leaf: Int, lightLeaf: Int) {
        val count = 6 + definition.variant / 3
        paint.color = leaf
        for (index in 0 until count) {
            val angle = Math.PI * 2 * index / count
            paint.color = if (index % 2 == 0) leaf else lightLeaf
            canvas.drawCircle(
                120f + (cos(angle) * 43f).toFloat(),
                102f + (sin(angle) * 39f).toFloat(),
                34f,
                paint,
            )
        }
        canvas.drawCircle(120f, 100f, 46f, paint)
    }

    private fun coniferTree(canvas: Canvas, leaf: Int, lightLeaf: Int) {
        for (layer in 0 until 3) {
            paint.color = if (layer == 1) lightLeaf else leaf
            val top = 28f + layer * 37f
            val bottom = top + 80f
            val half = 32f + layer * 17f
            path.reset()
            path.moveTo(120f, top)
            path.quadTo(111f, bottom - 23f, 120f - half, bottom)
            path.quadTo(120f, bottom - 9f, 120f + half, bottom)
            path.quadTo(130f, bottom - 25f, 120f, top)
            canvas.drawPath(path, paint)
        }
    }

    private fun heartTree(canvas: Canvas, lightLeaf: Int) {
        path.reset()
        path.moveTo(120f, 163f)
        path.cubicTo(90f, 142f, 51f, 115f, 57f, 78f)
        path.cubicTo(62f, 43f, 105f, 41f, 120f, 67f)
        path.cubicTo(137f, 41f, 179f, 44f, 183f, 78f)
        path.cubicTo(189f, 116f, 149f, 144f, 120f, 163f)
        canvas.drawPath(path, paint)
        paint.color = lightLeaf
        canvas.drawCircle(87f, 80f, 17f, paint)
    }

    private fun umbrellaTree(canvas: Canvas, lightLeaf: Int) {
        canvas.drawOval(48f, 55f, 192f, 137f, paint)
        canvas.drawCircle(70f, 108f, 29f, paint)
        canvas.drawCircle(170f, 108f, 29f, paint)
        paint.color = lightLeaf
        canvas.drawOval(75f, 65f, 137f, 100f, paint)
    }

    private fun drawDecorations(canvas: Canvas) {
        val accent = Color.parseColor(definition.accentColor)
        paint.color = accent
        val positions = arrayOf(80f to 74f, 150f to 92f, 112f to 122f)
        positions.forEachIndexed { index, (x, y) ->
            if (definition.variant % 3 == 1) canvas.drawCircle(x, y, 7f, paint)
            else star(canvas, x + (definition.variant % 2) * 5f, y, if (index == 0) 10f else 8f)
        }
        paint.color = blend(accent, Color.WHITE, 0.15f)
        star(canvas, 184f, 40f + definition.variant % 3 * 9f, 12f)
        star(canvas, 49f, 49f, 7f)
    }

    private fun star(canvas: Canvas, x: Float, y: Float, radius: Float) {
        path.reset()
        for (point in 0 until 8) {
            val angle = -Math.PI / 2 + point * Math.PI / 4
            val r = if (point % 2 == 0) radius else radius * 0.28f
            val px = x + cos(angle).toFloat() * r
            val py = y + sin(angle).toFloat() * r
            if (point == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun blend(color: Int, other: Int, amount: Float): Int = Color.rgb(
        (Color.red(color) * (1f - amount) + Color.red(other) * amount).toInt(),
        (Color.green(color) * (1f - amount) + Color.green(other) * amount).toInt(),
        (Color.blue(color) * (1f - amount) + Color.blue(other) * amount).toInt(),
    )
}

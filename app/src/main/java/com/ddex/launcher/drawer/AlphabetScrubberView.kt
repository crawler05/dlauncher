package com.ddex.launcher.drawer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class AlphabetScrubberView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    var onLetterSelected: ((String) -> Unit)? = null

    private val letters = listOf("#") + ('A'..'Z').map { it.toString() }
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(105, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(
            android.graphics.Typeface.DEFAULT,
            android.graphics.Typeface.BOLD
        )
    }
    private var selectedIndex = 0

    init {
        isClickable = true
        isFocusable = true
        contentDescription = "Alphabet app index"
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val cellHeight = height.toFloat() / letters.size
        val radius = width / 2f
        canvas.drawRoundRect(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            radius,
            radius,
            backgroundPaint
        )
        textPaint.textSize = (cellHeight * 0.62f)
            .coerceAtMost(10f * resources.displayMetrics.density)
            .coerceAtLeast(6f)
        letters.forEachIndexed { index, letter ->
            textPaint.color = if (index == selectedIndex) {
                Color.WHITE
            } else {
                Color.argb(185, 255, 255, 255)
            }
            val baseline = (index + 0.5f) * cellHeight -
                    (textPaint.ascent() + textPaint.descent()) / 2f
            canvas.drawText(letter, width / 2f, baseline, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (height <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                selectLetter(event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                selectLetter(event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                selectLetter(event.y)
                performClick()
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun selectLetter(y: Float) {
        val cellHeight = height.toFloat() / letters.size
        selectedIndex = (y / cellHeight).toInt().coerceIn(0, letters.lastIndex)
        onLetterSelected?.invoke(letters[selectedIndex])
        invalidate()
    }
}

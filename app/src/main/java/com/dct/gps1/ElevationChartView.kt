package com.dct.gps1

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

class ElevationChartView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    // Premenná na nastavenie maximálnej výšky grafu (napr. 0.95f = 95%)
    private val MAX_CHART_HEIGHT_PERCENTAGE = 0.95f

    private val altitudes = mutableListOf<Float>()
    private val barPaint = Paint().apply {
        color = Color.rgb(0, 150, 0) // Tmavozelená farba stĺpcov
        style = Paint.Style.FILL
    }
    private val backgroundPaint = Paint().apply {
        color = Color.rgb(200, 208, 200) // Farba pozadia grafu, zhodná s LCD
    }

    fun updateData(newAltitudes: List<Float>) {
        altitudes.clear()
        altitudes.addAll(newAltitudes)
        invalidate() // Povie systému, aby prekreslil toto zobrazenie
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Vykreslenie pozadia
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)

        if (altitudes.isEmpty()) {
            return // Ak nemáme dáta, nič nekreslíme
        }

        val maxAltitude = altitudes.maxOrNull() ?: 0f
        val minAltitude = altitudes.minOrNull() ?: 0f
        val altitudeRange = maxAltitude - minAltitude

        val barWidth = if (altitudes.size > 0) width.toFloat() / altitudes.size else 0f

        // Vypočítame si reálnu výšku plochy pre kreslenie grafu
        val chartDrawableHeight = height * MAX_CHART_HEIGHT_PERCENTAGE
        // Vypočítame si odsadenie zhora, aby graf nezačínal úplne na hrane
        val topOffset = height * (1 - MAX_CHART_HEIGHT_PERCENTAGE)

        for (i in altitudes.indices) {
            val currentAltitude = altitudes[i]

            // Normalizácia výšky stĺpca, aby sa zmestil do zobrazenia
            val normalizedHeight = if (altitudeRange > 0) {
                (currentAltitude - minAltitude) / altitudeRange
            } else {
                0.5f // Ak je výška stále rovnaká, kreslíme stĺpce do polovice
            }

            val barHeight = normalizedHeight * chartDrawableHeight
            val top = topOffset + (chartDrawableHeight - barHeight)
            val left = i * barWidth
            val right = left + barWidth
            val bottom = height.toFloat()

            canvas.drawRect(left, top, right, bottom, barPaint)
        }
    }
}
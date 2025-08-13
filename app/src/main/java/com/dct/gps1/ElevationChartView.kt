package com.dct.gps1

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

class ElevationChartView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    // Premenná, ktorú si môžete upraviť podľa potreby
    private val BAR_WIDTH = 15f // Pevná šírka jedného stĺpca v pixeloch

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

        if (altitudes.isEmpty() || width == 0) {
            return // Ak nemáme dáta alebo šírku, nič nekreslíme
        }

        // Vypočítame, koľko stĺpcov sa zmestí na obrazovku
        val maxBarsThatFit = (width / BAR_WIDTH).toInt()

        // Zoberieme len posledné dáta, ktoré sa zmestia
        val relevantAltitudes = if (altitudes.size > maxBarsThatFit) {
            altitudes.subList(altitudes.size - maxBarsThatFit, altitudes.size)
        } else {
            altitudes
        }

        if (relevantAltitudes.isEmpty()) return

        val maxAltitude = relevantAltitudes.maxOrNull() ?: 0f
        val minAltitude = relevantAltitudes.minOrNull() ?: 0f
        val altitudeRange = max(1f, maxAltitude - minAltitude) // Zabezpečíme, aby sme nedelili nulou

        for (i in relevantAltitudes.indices) {
            val currentAltitude = relevantAltitudes[i]

            // Normalizácia výšky stĺpca podľa viditeľných dát
            val normalizedHeight = (currentAltitude - minAltitude) / altitudeRange

            val barHeight = normalizedHeight * height
            val top = height - barHeight
            val left = i * BAR_WIDTH
            val right = left + BAR_WIDTH
            val bottom = height.toFloat()

            canvas.drawRect(left, top, right, bottom, barPaint)
        }
    }
}
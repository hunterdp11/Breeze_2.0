package com.dpx.breeze.ui.screens

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sqrt

internal enum class BackdropMotion(val zoom: Float, val drift: Float) {
    Primary(0.045f, 0.032f),
    Secondary(0.055f, 0.038f);

    // At minimum scale the square's inradius must still reach the furthest
    // corner, including simultaneous travel along both axes. Allow two pixels
    // per edge for integer placement and texture filtering.
    private val usableFraction = 1.0 - zoom - 2.0 * sqrt(2.0) * drift

    fun sidePx(width: Int, height: Int): Int =
        ceil((hypot(width.toDouble(), height.toDouble()) + 4.0) / usableFraction).toInt()
}

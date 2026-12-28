package com.example.faceblur.ui

enum class BrushDirection { INCREASE, DECREASE }

/** One source of truth for the brush slider and the last Plus/Minus adjustment. */
data class BrushControlState(
    val size: Int = DEFAULT_SIZE,
    val activeDirection: BrushDirection = BrushDirection.INCREASE
) {
    fun adjust(direction: BrushDirection, step: Int = STEP): BrushControlState {
        val amount = step.coerceAtLeast(1) * if (direction == BrushDirection.INCREASE) 1 else -1
        return copy(size = (size + amount).coerceIn(MIN_SIZE, MAX_SIZE), activeDirection = direction)
    }

    fun moveSlider(value: Int): BrushControlState {
        val next = value.coerceIn(MIN_SIZE, MAX_SIZE)
        val direction = when {
            next > size -> BrushDirection.INCREASE
            next < size -> BrushDirection.DECREASE
            else -> activeDirection
        }
        return copy(size = next, activeDirection = direction)
    }

    companion object {
        const val MIN_SIZE = 5
        const val MAX_SIZE = 100
        const val STEP = 10
        const val DEFAULT_SIZE = 30
    }
}

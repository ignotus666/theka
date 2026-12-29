package dev.daryl.folio.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Scales a portrait column count proportionally when the device is in landscape
 * so tiles keep roughly the same physical size instead of stretching much larger.
 */
@Composable
fun effectiveGridColumns(portraitCols: Int): Int {
    val config = LocalConfiguration.current
    val w = config.screenWidthDp
    val h = config.screenHeightDp
    return if (w > h && h > 0) {
        val ratio = w.toFloat() / h.toFloat()
        (portraitCols * ratio).roundToInt().coerceIn(portraitCols + 1, 8)
    } else {
        portraitCols
    }
}

/**
 * Reliable 2-finger pinch gesture on PointerEventPass.Initial that resizes a grid
 * between [minCols] and [maxCols] by measuring the direct distance between the two fingers.
 * Pinch out (spread fingers) -> fewer, larger tiles. Pinch in -> more, smaller tiles.
 */
fun Modifier.pinchToResizeColumns(
    columns: Int,
    minCols: Int = 2,
    maxCols: Int = 4,
    onColumnsChange: (Int) -> Unit,
): Modifier = pinchToResizeAtY(
    onPinch = { pinchY, expand ->
        val next = (if (expand) columns - 1 else columns + 1).coerceIn(minCols, maxCols)
        if (next != columns) {
            onColumnsChange(next)
            true
        } else false
    },
)

/**
 * General 2-finger pinch detector that reports the vertical midpoint [pinchY] of the pinch
 * and whether the user spread fingers apart ([expand] = true) or pinched together ([expand] = false).
 * Return true from [onPinch] when a column change occurred to fire the haptic tick.
 */
fun Modifier.pinchToResizeAtY(
    onPinch: (pinchY: Float, expand: Boolean) -> Boolean,
): Modifier = composed {
    val view = LocalView.current
    val latestOnPinch by rememberUpdatedState(onPinch)

    fun tick() {
        val ok = view.performHapticFeedback(
            HapticFeedbackConstants.CONTEXT_CLICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
        )
        if (!ok) {
            view.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
            )
        }
    }

    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var startSpan = 0f
            var startMidY = 0f
            var snapped = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    val p0 = pressed[0].position
                    val p1 = pressed[1].position
                    val span = hypot(p0.x - p1.x, p0.y - p1.y)
                    if (startSpan <= 0f) {
                        startSpan = span.coerceAtLeast(1f)
                        startMidY = (p0.y + p1.y) / 2f
                    } else if (!snapped) {
                        val ratio = span / startSpan
                        if (ratio >= 1.22f) {
                            if (latestOnPinch(startMidY, true)) tick()
                            snapped = true
                        } else if (ratio <= 0.80f) {
                            if (latestOnPinch(startMidY, false)) tick()
                            snapped = true
                        }
                    }
                    pressed.forEach { it.consume() }
                } else {
                    startSpan = 0f
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

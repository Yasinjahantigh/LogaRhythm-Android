package com.yasinjahantigh.logarhythm.feature.floating

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.hypot

/**
 * Transparent host container for the floating orb ComposeView.
 * Intercepts raw screen-coordinate drags when collapsed for jitter-free movement along screen
 * edges, passes taps cleanly to Compose, and collapses the radial arc on outside touches.
 */
internal class OverlayOrbHostView(
    context: Context,
    private val isExpandedProvider: () -> Boolean,
    private val onDragStart: (rawX: Float, rawY: Float) -> Unit,
    private val onDragMove: (rawX: Float, rawY: Float) -> Unit,
    private val onDragEnd: () -> Unit,
    private val onOutsideTouch: () -> Unit
) : FrameLayout(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var isDragging = false

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            if (isExpandedProvider()) {
                onOutsideTouch()
            }
            return false
        }
        if (isExpandedProvider()) {
            isDragging = false
            return false
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = ev.rawX
                downRawY = ev.rawY
                isDragging = false
                onDragStart(ev.rawX, ev.rawY)
            }
            MotionEvent.ACTION_MOVE -> {
                val dist = hypot(ev.rawX - downRawX, ev.rawY - downRawY)
                if (dist > touchSlop) {
                    isDragging = true
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            if (isExpandedProvider()) {
                onOutsideTouch()
            }
            return true
        }
        if (!isDragging) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                onDragMove(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                onDragEnd()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

package com.wiwolf.music

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.LinearLayout

class SwipeUpLinearLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    var onSwipeUp: (() -> Unit)? = null

    private var downX = 0f
    private var downY = 0f
    private var isSwipe = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; isSwipe = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                // geser ke atas = dy negatif
                if (dy < -slop && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                    isSwipe = true
                    return true
                }
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (isSwipe) {
            if (ev.action == MotionEvent.ACTION_UP) {
                onSwipeUp?.invoke()
                isSwipe = false
            }
            return true
        }
        return super.onTouchEvent(ev)
    }
}
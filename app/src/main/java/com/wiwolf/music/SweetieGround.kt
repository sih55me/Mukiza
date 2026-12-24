package com.wiwolf.music

import android.content.Context
import android.os.Build
import android.util.AttributeSet
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher


// a root view for custom popup
open class SweetieGround @JvmOverloads constructor(context: Context, attr: AttributeSet?=null, defStyleA:Int=0, defStyleR:Int=0) : FrameLayout(context, attr,defStyleA,defStyleR) {



    private var backCallback: OnBackInvokedCallback? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback = OnBackInvokedCallback {
                defaultOnBack()
            }
            findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                backCallback!!
            )
        }

        defaultOnShow()
    }



    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let {
                findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(it)
            }
        }
        defaultOnDestroy()
    }

    // Fallback untuk Android 12 ke bawah
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK &&
            event.action == KeyEvent.ACTION_UP
        ) {
            defaultOnBack()
            Log.e("O1111","OOI(UD9SYU(")
            return true
        }
        return super.dispatchKeyEvent(event)
    }


    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if(event?.action == MotionEvent.ACTION_OUTSIDE){
            Log.e("32132esd","OOI(UD9SYU(")
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)?.removeView(this)
            return true
        }
        return super.onTouchEvent(event)
    }

    open var defaultOnShow= fun(){

    }

    open var defaultOnDestroy= fun(){

    }
    open var defaultOnBack = fun(){
        if(this.parent != null){
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)?.removeView(this)
        }
    }
}
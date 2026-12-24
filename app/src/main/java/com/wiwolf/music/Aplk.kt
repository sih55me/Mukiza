package com.wiwolf.music

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.WindowManager

class Aplk: Application() {


    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(p0: Activity, p1: Bundle?) {
                p0.window.attributes.rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_SEAMLESS
                p0.window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }

            override fun onActivityDestroyed(p0: Activity) {
                
            }

            override fun onActivityPaused(p0: Activity) {
                
            }

            override fun onActivityResumed(p0: Activity) {
                
            }

            override fun onActivitySaveInstanceState(p0: Activity, p1: Bundle) {
                
            }

            override fun onActivityStarted(p0: Activity) {
                
            }

            override fun onActivityStopped(p0: Activity) {
                
            }
        })
    }
}
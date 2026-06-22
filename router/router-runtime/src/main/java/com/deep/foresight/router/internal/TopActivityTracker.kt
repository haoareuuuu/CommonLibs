package com.deep.foresight.router.internal

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

object TopActivityTracker : Application.ActivityLifecycleCallbacks {
    private var topRef: WeakReference<Activity>? = null
    val top: Activity? get() = topRef?.get()

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityResumed(activity: Activity) { topRef = WeakReference(activity) }
    override fun onActivityPaused(activity: Activity) {
        if (topRef?.get() === activity) topRef = null
    }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}

package com.deep.foresight.router.internal

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

object TopActivityTracker : Application.ActivityLifecycleCallbacks {
    private var application: Application? = null
    private var topRef: WeakReference<Activity>? = null
    val top: Activity? get() = topRef?.get()
    val app: Application? get() = application

    fun install(app: Application) {
        application = app
        // 先反注册再注册，保证对同一/不同 app 多次调用都幂等。
        app.unregisterActivityLifecycleCallbacks(this)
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

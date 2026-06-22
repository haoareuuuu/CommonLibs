package com.deep.foresight.router

import android.app.Activity
import android.os.Looper
import androidx.fragment.app.FragmentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class ResultHostActivity : FragmentActivity()
class ResultTargetActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class NavigationForResultTest {
    @Test fun launches_target_for_result() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://result/target", ResultTargetActivity::class.java)
        val host = Robolectric.buildActivity(ResultHostActivity::class.java).setup().get()

        XbotRouter.route("app://result/target?k=v").navigationForResult(host) { _, _ -> }
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull("应发起目标 Activity 求结果", started)
        assertEquals(ResultTargetActivity::class.java.name, started.component?.className)
    }
}

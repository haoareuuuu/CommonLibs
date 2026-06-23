package com.deep.foresight.router

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class RemapOldTarget : Activity()
class RemapNewTarget : Activity()

@RunWith(RobolectricTestRunner::class)
class RemapDispatchTest {
    @Test fun remaps_to_new_target() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://remap/old", RemapOldTarget::class.java)
        XbotRouter.register("app://remap/new", RemapNewTarget::class.java)
        XbotRouter.setRemap(mapOf("app://remap/old" to "app://remap/new"))
        val host = Robolectric.buildActivity(Activity::class.java).setup().get()

        XbotRouter.routeBlocking("app://remap/old", host)

        assertEquals(RemapNewTarget::class.java.name, shadowOf(host).nextStartedActivity?.component?.className)
    }
}

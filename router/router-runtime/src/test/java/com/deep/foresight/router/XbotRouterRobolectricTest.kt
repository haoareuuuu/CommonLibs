package com.deep.foresight.router

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class RouteHostActivity : Activity()
class RouteTargetActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class XbotRouterRobolectricTest {
    @Test fun routes_to_registered_activity_via_dsl() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://demo/target", RouteTargetActivity::class.java)

        val host = Robolectric.buildActivity(RouteHostActivity::class.java).setup().get()

        XbotRouter.routeBlocking("app://demo/target?id=9", host)

        val started = shadowOf(host).nextStartedActivity
        assertNotNull(started)
        assertEquals(RouteTargetActivity::class.java.name, started.component?.className)
        assertEquals("9", started.getStringExtra("id"))
    }
}

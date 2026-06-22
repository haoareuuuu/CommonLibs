package com.deep.foresight.router.h5

import android.app.Activity
import android.os.Looper
import com.deep.foresight.router.XbotRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class H5Host : Activity()
class H5Target : Activity()

@RunWith(RobolectricTestRunner::class)
class RouterJsBridgeTest {
    @Test fun js_route_call_navigates_to_native() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://h5/target", H5Target::class.java)
        val host = Robolectric.buildActivity(H5Host::class.java).setup().get() // 成为栈顶

        RouterJsBridge().route("app://h5/target?x=1")
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull("应拉起原生目标", started)
        assertEquals(H5Target::class.java.name, started.component?.className)
        assertEquals("1", started.getStringExtra("x"))
    }

    @Test fun handleUrl_returns_true_only_for_matching_scheme() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://h5/target", H5Target::class.java)
        Robolectric.buildActivity(H5Host::class.java).setup()
        val bridge = RouterJsBridge()

        assertTrue(bridge.handleUrl("app://h5/target"))
        assertFalse(bridge.handleUrl("https://example.com"))
    }
}

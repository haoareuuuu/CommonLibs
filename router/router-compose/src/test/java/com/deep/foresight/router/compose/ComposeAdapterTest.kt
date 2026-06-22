package com.deep.foresight.router.compose

import android.app.Activity
import android.os.Bundle
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class FakeComposeHost : Activity(), NavGraphHost {
    var lastRoute: String? = null
    override fun navigateInGraph(route: String, args: Bundle): Boolean { lastRoute = route; return true }
}
class OtherActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class ComposeAdapterTest {
    private val adapter = ComposeAdapter()
    private fun entry() = RouteEntry(
        "app://live/room", RouteType.COMPOSE, "ignored",
        hostClassName = FakeComposeHost::class.java.name, graphRoute = "room"
    )

    @Test fun navigates_in_graph_when_top_is_host() {
        XbotRouter.init(RuntimeEnvironment.getApplication()) // 安装 TopActivityTracker
        val host = Robolectric.buildActivity(FakeComposeHost::class.java).setup().get() // 成为栈顶
        val handled = adapter.dispatch(host, RouteRequest.of("app://live/room?id=1"), entry(), NavOptions())
        assertTrue(handled)
        assertEquals("room", host.lastRoute)
    }

    @Test fun starts_host_activity_when_top_is_not_host() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        val other = Robolectric.buildActivity(OtherActivity::class.java).setup().get()
        val handled = adapter.dispatch(other, RouteRequest.of("app://live/room?id=1"), entry(), NavOptions())
        assertTrue(handled)
        val started = shadowOf(other).nextStartedActivity
        assertNotNull(started)
        assertEquals(FakeComposeHost::class.java.name, started.component?.className)
        assertEquals("app://live/room?id=1", started.getStringExtra(ComposeAdapter.EXTRA_ROUTE_URI))
    }
}

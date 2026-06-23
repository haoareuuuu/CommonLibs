package com.deep.foresight.router

import android.app.Activity
import android.content.Context
import com.deep.foresight.router.adapter.ActivityAdapter
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteTable
import com.deep.foresight.router.core.RouteType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

class FbTargetActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class FallbackDispatchTest {
    @Before fun s() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun t() { Dispatchers.resetMain() }

    @Test fun falls_back_when_primary_dispatch_fails() = runTest {
        val host = Robolectric.buildActivity(Activity::class.java).setup().get()
        val table = RouteTable()
        table.register(RouteEntry("app://primary", RouteType.PROVIDER, "X", fallback = "app://fb/target"))
        table.register(RouteEntry("app://fb/target", RouteType.ACTIVITY, FbTargetActivity::class.java.name))
        val failing = object : RouteAdapter {
            override fun dispatch(c: Context?, r: RouteRequest, e: RouteEntry, o: NavOptions) = false
        }
        val dispatcher = Dispatcher(
            table,
            mapOf(RouteType.PROVIDER to failing, RouteType.ACTIVITY to ActivityAdapter()),
            emptyList()
        )
        val result = dispatcher.dispatch(host, RouteRequest.of("app://primary"), NavOptions())
        assertEquals(FbTargetActivity::class.java.name, shadowOf(host).nextStartedActivity?.component?.className)
        assertNotNull(result)
    }
}

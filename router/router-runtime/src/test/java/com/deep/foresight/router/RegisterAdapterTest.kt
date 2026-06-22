package com.deep.foresight.router

import android.content.Context
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteType
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

class PlaceholderTarget

@RunWith(RobolectricTestRunner::class)
class RegisterAdapterTest {
    @Test fun custom_adapter_handles_its_type() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        var handled = false
        XbotRouter.registerAdapter(RouteType.PROVIDER, object : RouteAdapter {
            override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
                handled = true; return true
            }
        })
        XbotRouter.register("app://adapter/x", PlaceholderTarget::class.java, RouteType.PROVIDER)

        XbotRouter.routeBlocking("app://adapter/x")
        assertTrue("自定义适配器应被调用", handled)
    }
}

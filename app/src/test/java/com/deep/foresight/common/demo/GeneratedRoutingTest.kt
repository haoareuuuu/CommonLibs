package com.deep.foresight.common.demo

import android.app.Activity
import com.deep.foresight.router.XbotRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class LauncherActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class GeneratedRoutingTest {
    @Test fun routes_via_ksp_generated_registry_without_manual_register() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        val host = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()

        // 注意：未调用 XbotRouter.register；路由表来自 KSP 生成 + ServiceLoader 聚合
        XbotRouter.routeBlocking("app://demo/target?id=99", host)

        val started = shadowOf(host).nextStartedActivity
        assertNotNull("应通过生成的注册表路由到 DemoTargetActivity", started)
        assertEquals(DemoTargetActivity::class.java.name, started.component?.className)
        assertEquals("99", started.getStringExtra("id"))
    }
}

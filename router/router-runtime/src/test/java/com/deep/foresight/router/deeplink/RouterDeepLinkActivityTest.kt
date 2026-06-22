package com.deep.foresight.router.deeplink

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import com.deep.foresight.router.XbotRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class DeepLinkTarget : Activity()

@RunWith(RobolectricTestRunner::class)
class RouterDeepLinkActivityTest {
    @Test fun parses_intent_data_and_routes_then_finishes() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://deep/target", DeepLinkTarget::class.java)

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("app://deep/target?id=42"))
        val controller = Robolectric.buildActivity(RouterDeepLinkActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()

        val deepLinkActivity = controller.get()
        val started = shadowOf(deepLinkActivity).nextStartedActivity
        assertNotNull("应路由到目标", started)
        assertEquals(DeepLinkTarget::class.java.name, started.component?.className)
        assertEquals("42", started.getStringExtra("id"))
        assertTrue("深链中转页应结束自身", deepLinkActivity.isFinishing)
    }
}

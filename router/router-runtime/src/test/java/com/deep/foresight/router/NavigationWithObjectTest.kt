package com.deep.foresight.router

import android.app.Activity
import com.deep.foresight.router.core.SerializationService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class ObjHostActivity : Activity()
class ObjTargetActivity : Activity()
data class ObjUser(val name: String)

class WithObjFakeService : SerializationService {
    override fun <T> parseObject(json: String, clazz: Class<T>): T? = null
    override fun toJson(instance: Any): String = (instance as ObjUser).name
}

@RunWith(RobolectricTestRunner::class)
class NavigationWithObjectTest {
    // XbotRouter 是单例，逐测试复位序列化服务，避免泄漏到其它测试类。
    @Before fun resetService() { XbotRouter.setSerializationService(null) }

    @Test fun withObject_serializes_into_extras_string() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.setSerializationService(WithObjFakeService())
        XbotRouter.register("app://demo/obj", ObjTargetActivity::class.java)
        val host = Robolectric.buildActivity(ObjHostActivity::class.java).setup().get()

        XbotRouter.route("app://demo/obj")
            .withObject("user", ObjUser("Ada"))
            .navigation(host)
        shadowOf(host.mainLooper).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull(started)
        assertEquals("Ada", started.getStringExtra("user"))
    }

    @Test fun withObject_throws_when_no_service() {
        XbotRouter.setSerializationService(null)
        try {
            XbotRouter.route("app://demo/obj").withObject("user", ObjUser("Ada"))
            fail("应抛 IllegalStateException")
        } catch (e: IllegalStateException) {
            // 预期
        }
    }
}

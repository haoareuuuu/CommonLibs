package com.deep.foresight.router

import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.deep.foresight.router.core.SerializationService

class InjectTarget {
    @JvmField var id: String = ""
    @JvmField var count: Int = 0
}

// 模拟 KSP 生成物：FQN 必须是 <目标类FQN>_ParamInjector
class InjectTarget_ParamInjector : ParamInjector {
    override fun inject(target: Any, extras: Bundle?) {
        if (extras == null) return
        val t = target as InjectTarget
        extras.getString("id")?.let { t.id = it }
        t.count = extras.getInt("count", t.count)
    }
}

data class Profile(val nick: String, val age: Int)

class ProfileTarget {
    @JvmField var profile: Profile? = null
}

// 模拟 KSP 生成物：POJO 字段走 deserializeParam
class ProfileTarget_ParamInjector : ParamInjector {
    override fun inject(target: Any, extras: Bundle?) {
        if (extras == null) return
        val t = target as ProfileTarget
        extras.getString("profile")?.let { j ->
            XbotRouter.deserializeParam(j, Profile::class.java)?.let { t.profile = it }
        }
    }
}

// 约定 JSON 形如 "nick|age"，避免在测试里引 Gson
class FakeSerializationService : SerializationService {
    @Suppress("UNCHECKED_CAST")
    override fun <T> parseObject(json: String, clazz: Class<T>): T? {
        val parts = json.split("|")
        return Profile(parts[0], parts[1].toInt()) as T
    }
    override fun toJson(instance: Any): String {
        val p = instance as Profile
        return "${p.nick}|${p.age}"
    }
}

@RunWith(RobolectricTestRunner::class)
class ParamInjectRuntimeTest {
    // XbotRouter 是单例，逐测试复位序列化服务，避免跨测试状态泄漏。
    @Before fun resetService() { XbotRouter.setSerializationService(null) }

    @Test fun inject_reads_values_via_generated_injector() {
        val target = InjectTarget()
        val extras = Bundle().apply { putString("id", "abc"); putInt("count", 7) }
        XbotRouter.injectFrom(target, extras)
        assertEquals("abc", target.id)
        assertEquals(7, target.count)
    }

    @Test fun injects_pojo_via_serialization_service() {
        XbotRouter.setSerializationService(FakeSerializationService())
        val target = ProfileTarget()
        val extras = Bundle().apply { putString("profile", "Ada|30") }
        XbotRouter.injectFrom(target, extras)
        assertEquals(Profile("Ada", 30), target.profile)
    }

    @Test fun pojo_injection_skips_when_no_service() {
        XbotRouter.setSerializationService(null)
        val target = ProfileTarget()
        val extras = Bundle().apply { putString("profile", "Ada|30") }
        XbotRouter.injectFrom(target, extras)
        assertNull(target.profile)
    }
}

package com.deep.foresight.router

import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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

@RunWith(RobolectricTestRunner::class)
class ParamInjectRuntimeTest {
    @Test fun inject_reads_values_via_generated_injector() {
        val target = InjectTarget()
        val extras = Bundle().apply { putString("id", "abc"); putInt("count", 7) }
        XbotRouter.injectFrom(target, extras)
        assertEquals("abc", target.id)
        assertEquals(7, target.count)
    }
}

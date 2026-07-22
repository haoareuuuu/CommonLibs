package com.deep.foresight.router.core

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

interface IGreeter { fun hi(): String }
class GreeterImpl : IGreeter { override fun hi() = "hi" }

class ProviderGreeterImpl : IProvider, IGreeter {
    var initCount = 0
    var initializedContext: Context? = null
    override fun init(context: Context) {
        initCount++
        initializedContext = context
    }
    override fun hi() = "hi provider"
}

@RunWith(RobolectricTestRunner::class)
class ProviderCacheTest {
    @Test fun instantiates_and_caches_by_class_name() {
        val cache = ProviderCache()
        val a = cache.get(GreeterImpl::class.java.name)
        val b = cache.get(GreeterImpl::class.java.name)
        assertTrue(a is IGreeter)
        assertSame("应缓存同一实例", a, b)
    }

    @Test fun invokes_init_on_IProvider_when_instantiated() {
        val cache = ProviderCache()
        val app = RuntimeEnvironment.getApplication()
        val p = cache.get(ProviderGreeterImpl::class.java.name, app) as ProviderGreeterImpl
        assertEquals(1, p.initCount)
        assertSame(app, p.initializedContext)

        // get again should return the same instance and NOT call init again
        val p2 = cache.get(ProviderGreeterImpl::class.java.name, app) as ProviderGreeterImpl
        assertSame(p, p2)
        assertEquals(1, p2.initCount)
    }
}

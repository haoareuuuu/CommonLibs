package com.deep.foresight.router.core

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

interface IGreeter { fun hi(): String }
class GreeterImpl : IGreeter { override fun hi() = "hi" }

class ProviderCacheTest {
    @Test fun instantiates_and_caches_by_class_name() {
        val cache = ProviderCache()
        val a = cache.get(GreeterImpl::class.java.name)
        val b = cache.get(GreeterImpl::class.java.name)
        assertTrue(a is IGreeter)
        assertSame("应缓存同一实例", a, b)
    }
}

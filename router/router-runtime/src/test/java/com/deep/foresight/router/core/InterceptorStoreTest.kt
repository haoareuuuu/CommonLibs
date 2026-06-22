package com.deep.foresight.router.core

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreTestInterceptor : RouteInterceptor {
    override suspend fun intercept(chain: RouteInterceptor.Chain) = chain.proceed(chain.request)
}

class InterceptorStoreTest {
    @Test fun instantiates_and_caches() {
        val store = InterceptorStore()
        val a = store.get(StoreTestInterceptor::class.java.name)
        val b = store.get(StoreTestInterceptor::class.java.name)
        assertTrue(a is StoreTestInterceptor)
        assertSame(a, b)
    }
}

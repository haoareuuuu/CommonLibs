package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyGroupTest {
    private fun entry(p: String) = RouteEntry(p, RouteType.ACTIVITY, "T")

    @Test fun group_loader_invoked_only_on_first_match() {
        val t = RouteTable()
        var liveCalls = 0
        var shopCalls = 0
        t.registerLazyGroup("live") { liveCalls++; listOf(entry("app://live/room")) }
        t.registerLazyGroup("shop") { shopCalls++; listOf(entry("app://shop/home")) }
        assertTrue(t.pendingGroups().containsAll(setOf("live", "shop")))
        assertEquals("注册阶段不应实例化任何组", 0, liveCalls)

        assertNotNull(t.match("app://live/room"))
        assertEquals("live 命中一次", 1, liveCalls)
        assertEquals("shop 未命中不实例化", 0, shopCalls)
        assertFalse("命中后 live 不再 pending", t.pendingGroups().contains("live"))
        assertTrue("shop 仍 pending", t.pendingGroups().contains("shop"))
    }
}

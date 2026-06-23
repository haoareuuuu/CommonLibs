package com.deep.foresight.router.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyGroupTest {
    private fun e(p: String) = RouteEntry(p, RouteType.ACTIVITY, "T")

    @Test fun group_loaded_only_on_first_match() {
        val t = RouteTable()
        t.registerAllLazy(listOf(e("app://live/room"), e("app://shop/home")))
        assertTrue(t.pendingGroups().containsAll(setOf("live", "shop")))

        assertNotNull(t.match("app://live/room"))
        assertFalse("命中 live 后 live 不再 pending", t.pendingGroups().contains("live"))
        assertTrue("未命中的 shop 仍 pending", t.pendingGroups().contains("shop"))
    }
}

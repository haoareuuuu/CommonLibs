package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteTableTest {
    private fun entry(pattern: String) =
        RouteEntry(pattern, RouteType.ACTIVITY, "com.x.Target")

    @Test fun matches_exact() {
        val t = RouteTable()
        t.register(entry("app://live/room"))
        val m = t.match("app://live/room")!!
        assertEquals("app://live/room", m.entry.pattern)
        assertEquals(emptyMap<String, String>(), m.pathParams)
    }

    @Test fun matches_path_param() {
        val t = RouteTable()
        t.register(entry("app://user/{id}"))
        val m = t.match("app://user/42")!!
        assertEquals("app://user/{id}", m.entry.pattern)
        assertEquals(mapOf("id" to "42"), m.pathParams)
    }

    @Test fun exact_wins_over_pattern() {
        val t = RouteTable()
        t.register(entry("app://user/{id}"))
        t.register(entry("app://user/me"))
        assertEquals("app://user/me", t.match("app://user/me")!!.entry.pattern)
    }

    @Test fun returns_null_when_no_match() {
        val t = RouteTable()
        t.register(entry("app://a/b"))
        assertNull(t.match("app://a/b/c"))
    }
}

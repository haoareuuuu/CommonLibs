package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Test

class UriParserTest {
    @Test fun parses_scheme_host_path_query() {
        val p = UriParser.parse("app://live/room?id=123&from=push")
        assertEquals("app", p.scheme)
        assertEquals("live", p.host)
        assertEquals("/room", p.path)
        assertEquals(mapOf("id" to "123", "from" to "push"), p.query)
        assertEquals("app://live/room", p.routeKey)
    }

    @Test fun parses_host_only_without_path() {
        val p = UriParser.parse("app://settings")
        assertEquals("settings", p.host)
        assertEquals("", p.path)
        assertEquals("app://settings", p.routeKey)
    }

    @Test fun decodes_query_values() {
        val p = UriParser.parse("app://web?url=https%3A%2F%2Fa.com%2Fx")
        assertEquals("https://a.com/x", p.query["url"])
    }
}

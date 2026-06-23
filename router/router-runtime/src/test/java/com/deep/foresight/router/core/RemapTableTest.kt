package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemapTableTest {
    @Test fun resolves_none_to_and_disabled() {
        val t = RemapTable()
        t.set(mapOf("app://a" to "app://b", "app://x" to null))
        assertTrue(t.resolve("app://untouched") is RemapTable.Result.None)
        assertEquals("app://b", (t.resolve("app://a") as RemapTable.Result.To).uri)
        assertTrue(t.resolve("app://x") is RemapTable.Result.Disabled)
    }
}

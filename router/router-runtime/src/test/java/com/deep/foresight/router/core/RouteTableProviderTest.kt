package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTableProviderTest {
    @Test fun registers_and_finds_provider_by_class_or_interface() {
        val table = RouteTable()
        val entry = RouteEntry(
            pattern = "app://service/greeter",
            type = RouteType.PROVIDER,
            className = "com.deep.foresight.router.core.GreeterImpl",
            providerInterfaces = listOf("com.deep.foresight.router.core.IGreeter")
        )
        table.register(entry)

        val byClass = table.findProviderEntry("com.deep.foresight.router.core.GreeterImpl")
        assertNotNull(byClass)
        assertEquals(entry, byClass)

        val byInterface = table.findProviderEntry("com.deep.foresight.router.core.IGreeter")
        assertNotNull(byInterface)
        assertEquals(entry, byInterface)

        assertNull(table.findProviderEntry("com.deep.foresight.router.core.NonExistent"))
    }

    @Test fun lazy_loads_groups_when_finding_provider_entry() {
        val table = RouteTable()
        var loaded = false
        table.registerLazyGroup("service") {
            loaded = true
            listOf(
                RouteEntry(
                    pattern = "app://service/lazy_greeter",
                    type = RouteType.PROVIDER,
                    className = "com.deep.foresight.router.core.LazyGreeterImpl",
                    providerInterfaces = listOf("com.deep.foresight.router.core.ILazyGreeter")
                )
            )
        }

        assertNull(table.findProviderEntry("com.deep.foresight.router.core.ILazyGreeter_NotLoadedYet_ButWillLoadAll"))
        // Calling findProviderEntry triggers loadAllPendingGroups if not directly found in providerIndex
        assertTrue(loaded)
        assertNotNull(table.findProviderEntry("com.deep.foresight.router.core.ILazyGreeter"))
    }
}

package com.deep.foresight.router.core

import org.junit.Assert.assertNotNull
import org.junit.Test

class RouteRegistryLoaderTest {
    @Test fun loads_registries_via_service_loader() {
        val table = RouteTable()
        RouteRegistryLoader.loadInto(table)
        assertNotNull(table.match("app://live/room"))
    }
}

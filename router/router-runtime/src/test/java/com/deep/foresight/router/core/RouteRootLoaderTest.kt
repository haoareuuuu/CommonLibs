package com.deep.foresight.router.core

import org.junit.Assert.assertNotNull
import org.junit.Test

class RouteRootLoaderTest {
    @Test fun loads_roots_via_service_loader_and_lazy_resolves_group() {
        val table = RouteTable()
        RouteRootLoader.loadInto(table)
        assertNotNull(table.match("app://live/room"))
    }
}

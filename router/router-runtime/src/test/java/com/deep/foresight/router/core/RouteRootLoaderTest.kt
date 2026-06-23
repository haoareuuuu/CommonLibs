package com.deep.foresight.router.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRootLoaderTest {
    @Test fun root_loads_directory_then_group_resolves_lazily_on_first_match() {
        val table = RouteTable()
        RouteRootLoader.loadInto(table)
        // Root 目录已加载，但该 group 的节点尚未实例化（仍在 pending）
        assertTrue("加载 Root 后 group 应仅在目录中待加载", table.pendingGroups().contains("live"))

        assertNotNull("首次 match 触发该 group 懒实例化", table.match("app://live/room"))

        assertFalse("命中后该 group 不再 pending", table.pendingGroups().contains("live"))
    }
}

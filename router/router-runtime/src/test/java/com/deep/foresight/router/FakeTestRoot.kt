package com.deep.foresight.router

import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteGroup
import com.deep.foresight.router.core.RouteRoot
import com.deep.foresight.router.core.RouteType

class FakeTestGroup : RouteGroup {
    override fun routes(): List<RouteEntry> = listOf(
        RouteEntry("app://live/room", RouteType.ACTIVITY, "com.demo.RoomActivity")
    )
}

class FakeTestRoot : RouteRoot {
    override fun groups(): Map<String, String> = mapOf(
        "live" to "com.deep.foresight.router.FakeTestGroup"
    )
}

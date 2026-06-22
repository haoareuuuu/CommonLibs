package com.deep.foresight.router

import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRegistry
import com.deep.foresight.router.core.RouteType

class FakeTestRegistry : RouteRegistry {
    override fun routes(): List<RouteEntry> = listOf(
        RouteEntry("app://live/room", RouteType.ACTIVITY, "com.demo.RoomActivity")
    )
}

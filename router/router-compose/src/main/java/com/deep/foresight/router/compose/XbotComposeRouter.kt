package com.deep.foresight.router.compose

import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.core.RouteType

/** 在 XbotRouter.init 之后调用，把 Compose 适配器接入。 */
object XbotComposeRouter {
    fun install() {
        XbotRouter.registerAdapter(RouteType.COMPOSE, ComposeAdapter())
    }
}

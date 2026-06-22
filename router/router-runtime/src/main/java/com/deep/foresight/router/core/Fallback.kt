package com.deep.foresight.router.core

/** 匹配失败时的全局兜底处理器。 */
typealias NotFoundHandler = (RouteRequest) -> Unit

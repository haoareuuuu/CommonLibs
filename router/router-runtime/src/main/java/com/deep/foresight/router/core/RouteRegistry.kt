package com.deep.foresight.router.core

/** 每个业务模块由 KSP 生成一个实现，并写入 META-INF/services 供 ServiceLoader 发现。 */
interface RouteRegistry {
    fun routes(): List<RouteEntry>
}

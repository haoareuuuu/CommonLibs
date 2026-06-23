package com.deep.foresight.router.core

/** 一个分组（group，按 host 段）的节点集合。KSP 为每个非空 group 生成一个实现。 */
interface RouteGroup {
    fun routes(): List<RouteEntry>
}

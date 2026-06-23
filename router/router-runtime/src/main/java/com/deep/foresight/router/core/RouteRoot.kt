package com.deep.foresight.router.core

/**
 * 一个模块的路由目录：group 名 -> 该 group 的 RouteGroup 实现类 FQN（字符串）。
 * 用 FQN 而非 Class 引用，确保加载 Root 时不触发 Group 类加载——这是按组懒加载的关键。
 * KSP 每模块生成一个实现并写入 META-INF/services 供 ServiceLoader 发现。
 */
interface RouteRoot {
    fun groups(): Map<String, String>
}

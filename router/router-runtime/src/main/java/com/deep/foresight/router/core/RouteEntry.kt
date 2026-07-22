package com.deep.foresight.router.core

/**
 * 一条路由记录。className/hostClassName 用 FQN 字符串保存，
 * 以便核心层保持无 android 依赖；Android 适配器在分发时用 Class.forName 解析。
 */
data class RouteEntry(
    val pattern: String,
    val type: RouteType,
    val className: String,
    val hostClassName: String? = null,
    val graphRoute: String? = null,
    val interceptorClassNames: List<String> = emptyList(),
    val fallback: String? = null,
    val providerInterfaces: List<String> = emptyList()
)

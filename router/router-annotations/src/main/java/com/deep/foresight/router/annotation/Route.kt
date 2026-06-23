package com.deep.foresight.router.annotation

import kotlin.reflect.KClass

/**
 * 标注一个可路由目标：Activity / Fragment / @Composable / Provider 实现类。
 *
 * @param path 完整路由，如 "app://live/room"，支持路径参数 "app://user/{id}"
 * @param host 图内目标（Compose/Fragment）的宿主 Activity，默认 Unit 表示无宿主（独立 Activity 或 Provider）
 * @param graphRoute 图内 route id（配合 host）
 * @param interceptors 该路由专属拦截器类
 * @param fallback 分发失败时跳转的降级路由（如出问题的原生页临时降级到 H5），为空则不降级
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
annotation class Route(
    val path: String,
    val host: KClass<*> = Unit::class,
    val graphRoute: String = "",
    val interceptors: Array<KClass<*>> = [],
    val fallback: String = ""
)

package com.deep.foresight.router.annotation

/** 标注全局/可发现拦截器。priority 越小越先执行。 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class Interceptor(val priority: Int = 0, val global: Boolean = true)

package com.deep.foresight.router.annotation

/** 标注需从路由参数注入的字段；name 为空时取字段名。Plan 2 实现 KSP 注入。 */
@Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.BINARY)
annotation class Param(val name: String = "")

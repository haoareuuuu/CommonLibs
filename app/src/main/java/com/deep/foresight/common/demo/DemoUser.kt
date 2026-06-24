package com.deep.foresight.common.demo

/**
 * 普通 POJO（既非 Parcelable 也非 Serializable），用于演示复杂对象传递：
 * 发送侧 withObject 序列化为 JSON 字符串、接收侧 @Param 经 SerializationService 反序列化注入。
 * 内嵌的 List<String> 由 Gson 按 DemoUser 的字段泛型签名正确还原（限制只针对“字段本身就是裸泛型容器”的情形）。
 */
data class DemoUser(val name: String, val age: Int, val tags: List<String>)

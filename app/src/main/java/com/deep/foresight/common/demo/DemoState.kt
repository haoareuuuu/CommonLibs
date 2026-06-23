package com.deep.foresight.common.demo

/** Demo 全局状态 + 简单日志总线：供首页日志面板展示「无跳转」的结果。 */
object DemoState {
    @Volatile var loggedIn: Boolean = false

    private val listeners = mutableListOf<(String) -> Unit>()
    private val buffer = StringBuilder()

    fun addListener(l: (String) -> Unit) {
        listeners.add(l)
        l(buffer.toString())
    }

    fun removeListener(l: (String) -> Unit) { listeners.remove(l) }

    fun log(msg: String) {
        buffer.append(msg).append('\n')
        val snapshot = buffer.toString()
        listeners.forEach { it(snapshot) }
    }

    fun clear() {
        buffer.setLength(0)
        listeners.forEach { it("") }
    }
}

package com.deep.foresight.router.core

/** 一次路由请求（不可变核心字段 + 运行期 extras）。 */
class RouteRequest internal constructor(
    val uri: String,
    val scheme: String,
    val host: String,
    val path: String,
    val query: Map<String, String>,
    val pathParams: Map<String, String>,
    val extras: MutableMap<String, Any?>
) {
    val routeKey: String get() = "$scheme://$host$path"

    fun withPathParams(params: Map<String, String>): RouteRequest =
        RouteRequest(uri, scheme, host, path, query, params, extras)

    companion object {
        fun of(uri: String): RouteRequest {
            val p = UriParser.parse(uri)
            return RouteRequest(uri, p.scheme, p.host, p.path, p.query, emptyMap(), mutableMapOf())
        }
    }
}

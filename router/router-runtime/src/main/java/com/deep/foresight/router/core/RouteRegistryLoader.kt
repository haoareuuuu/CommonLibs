package com.deep.foresight.router.core

import java.util.ServiceLoader

object RouteRegistryLoader {
    fun loadInto(
        table: RouteTable,
        classLoader: ClassLoader = RouteRegistryLoader::class.java.classLoader!!
    ) {
        ServiceLoader.load(RouteRegistry::class.java, classLoader).forEach { registry ->
            table.registerAll(registry.routes())
        }
    }
}

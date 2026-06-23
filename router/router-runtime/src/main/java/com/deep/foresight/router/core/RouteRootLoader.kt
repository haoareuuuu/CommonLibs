package com.deep.foresight.router.core

import java.util.ServiceLoader

object RouteRootLoader {
    fun loadInto(
        table: RouteTable,
        classLoader: ClassLoader = RouteRootLoader::class.java.classLoader!!
    ) {
        ServiceLoader.load(RouteRoot::class.java, classLoader).forEach { root ->
            root.groups().forEach { (group, fqn) ->
                table.registerLazyGroup(group) {
                    (Class.forName(fqn, true, classLoader).getDeclaredConstructor().newInstance() as RouteGroup).routes()
                }
            }
        }
    }
}

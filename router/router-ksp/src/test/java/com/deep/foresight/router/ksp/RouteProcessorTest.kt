package com.deep.foresight.router.ksp

import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspProcessorOptions
import com.tschuchort.compiletesting.kspSourcesDir
import com.tschuchort.compiletesting.symbolProcessorProviders
import com.tschuchort.compiletesting.useKsp2
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RouteProcessorTest {
    @Test fun generates_root_and_group_with_route_entry() {
        val src = SourceFile.kotlin(
            "Sample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            class LoginGuard
            @Route("app://live/room", interceptors = [LoginGuard::class], fallback = "app://web")
            class RoomActivity
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotation())
            useKsp2()
            symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
            kspProcessorOptions = mutableMapOf("routerModuleId" to "Demo")
            inheritClassPath = true
        }
        compilation.compile()
        val genDir = File(compilation.kspSourcesDir, "kotlin")
        val group = genDir.walkTopDown().firstOrNull { it.name == "Router_Demo_live_Group.kt" }
        val root = genDir.walkTopDown().firstOrNull { it.name == "Router_Demo_Root.kt" }
        assertTrue("应生成 Router_Demo_live_Group.kt", group != null)
        assertTrue("应生成 Router_Demo_Root.kt", root != null)
        val g = group!!.readText()
        assertTrue(g.contains(": RouteGroup"))
        assertTrue(g.contains("app://live/room"))
        assertTrue(g.contains("demo.LoginGuard"))
        assertTrue(g.contains("fallback = \"app://web\""))
        val r = root!!.readText()
        assertTrue(r.contains(": RouteRoot"))
        assertTrue(r.contains("\"live\" to \"com.deep.foresight.router.generated.Router_Demo_live_Group\""))
    }

    @Test fun generates_compose_entry_in_group() {
        val src = SourceFile.kotlin(
            "ComposeSample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            class MainActivity
            @Route(path = "app://live/room", host = MainActivity::class, graphRoute = "room")
            fun RoomScreen() {}
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotation())
            useKsp2()
            symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
            kspProcessorOptions = mutableMapOf("routerModuleId" to "Compose")
            inheritClassPath = true
        }
        compilation.compile()
        val genDir = File(compilation.kspSourcesDir, "kotlin")
        val group = genDir.walkTopDown().firstOrNull { it.name == "Router_Compose_live_Group.kt" }
        assertTrue("应生成 Router_Compose_live_Group.kt", group != null)
        val g = group!!.readText()
        assertTrue("应为 COMPOSE 类型", g.contains("RouteType.COMPOSE"))
        assertTrue("应带 hostClassName", g.contains("hostClassName = \"demo.MainActivity\""))
        assertTrue("应带 graphRoute", g.contains("graphRoute = \"room\""))
        assertTrue("应记录函数 className", g.contains("\"demo.RoomScreen\""))
    }

    @Test fun generates_provider_entry_with_provider_interfaces() {
        val src = SourceFile.kotlin(
            "ProviderSample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            interface IUserService
            @Route("app://service/user")
            class UserServiceImpl : IUserService
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotation())
            useKsp2()
            symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
            kspProcessorOptions = mutableMapOf("routerModuleId" to "Provider")
            inheritClassPath = true
        }
        compilation.compile()
        val genDir = File(compilation.kspSourcesDir, "kotlin")
        val group = genDir.walkTopDown().firstOrNull { it.name == "Router_Provider_service_Group.kt" }
        assertTrue("应生成 Router_Provider_service_Group.kt", group != null)
        val g = group!!.readText()
        assertTrue("应为 PROVIDER 类型", g.contains("RouteType.PROVIDER"))
        assertTrue("应提取 providerInterfaces", g.contains("providerInterfaces = listOf(\"demo.IUserService\")"))
    }

    private fun stubAnnotation() = SourceFile.kotlin(
        "RouteAnno.kt",
        """
        package com.deep.foresight.router.annotation
        import kotlin.reflect.KClass
        @Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
        annotation class Route(
            val path: String,
            val host: KClass<*> = Unit::class,
            val graphRoute: String = "",
            val interceptors: Array<KClass<*>> = [],
            val fallback: String = ""
        )
        """.trimIndent()
    )
}

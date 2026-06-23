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
    @Test fun generates_registry_with_route_entry() {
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
        val generated = File(compilation.kspSourcesDir, "kotlin")
            .walkTopDown().firstOrNull { it.name == "Router_Demo_Registry.kt" }
        assertTrue("应生成 Router_Demo_Registry.kt", generated != null)
        val text = generated!!.readText()
        assertTrue(text.contains("app://live/room"))
        assertTrue(text.contains("com.deep.foresight.router.core.RouteRegistry"))
        assertTrue(text.contains("interceptorClassNames"))
        assertTrue(text.contains("demo.LoginGuard"))
        assertTrue(text.contains("fallback = \"app://web\""))
    }

    @Test fun generates_compose_entry_for_function_target() {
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
        val generated = File(compilation.kspSourcesDir, "kotlin")
            .walkTopDown().firstOrNull { it.name == "Router_Compose_Registry.kt" }
        assertTrue("应生成 Router_Compose_Registry.kt（函数目标也要被处理）", generated != null)
        val text = generated!!.readText()
        assertTrue("应为 COMPOSE 类型", text.contains("RouteType.COMPOSE"))
        assertTrue("应带 hostClassName", text.contains("hostClassName = \"demo.MainActivity\""))
        assertTrue("应带 graphRoute", text.contains("graphRoute = \"room\""))
        assertTrue("应记录函数 className", text.contains("\"demo.RoomScreen\""))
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

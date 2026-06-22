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
            @Route("app://live/room")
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
            val interceptors: Array<KClass<*>> = []
        )
        """.trimIndent()
    )
}

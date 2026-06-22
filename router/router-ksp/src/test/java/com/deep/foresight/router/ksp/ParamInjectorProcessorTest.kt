package com.deep.foresight.router.ksp

import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspSourcesDir
import com.tschuchort.compiletesting.symbolProcessorProviders
import com.tschuchort.compiletesting.useKsp2
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ParamInjectorProcessorTest {
    @Test fun generates_param_injector() {
        val src = SourceFile.kotlin(
            "Sample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            import com.deep.foresight.router.annotation.Param
            @Route("app://user/profile")
            class ProfileActivity {
                @JvmField @Param("id") var userId: String = ""
                @JvmField @Param var count: Int = 0
            }
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotations())
            useKsp2()
            symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
            inheritClassPath = true
        }
        compilation.compile()
        val gen = File(compilation.kspSourcesDir, "kotlin")
            .walkTopDown().firstOrNull { it.name == "ProfileActivity_ParamInjector.kt" }
        assertTrue("应生成 ProfileActivity_ParamInjector.kt", gen != null)
        val text = gen!!.readText()
        assertTrue(text.contains("getString(\"id\")"))
        assertTrue(text.contains("getInt(\"count\""))
    }

    private fun stubAnnotations() = SourceFile.kotlin(
        "RouterAnno.kt",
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
        @Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
        annotation class Param(val name: String = "")
        """.trimIndent()
    )
}

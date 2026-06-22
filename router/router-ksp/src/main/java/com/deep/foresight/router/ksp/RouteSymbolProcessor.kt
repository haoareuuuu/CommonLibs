package com.deep.foresight.router.ksp

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import java.io.OutputStreamWriter

class RouteSymbolProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val options: Map<String, String>
) : SymbolProcessor {

    private data class Item(val pattern: String, val className: String, val type: String)

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val symbols = resolver
            .getSymbolsWithAnnotation("com.deep.foresight.router.annotation.Route")
            .filterIsInstance<KSClassDeclaration>()
            .toList()
        if (symbols.isEmpty()) return emptyList()

        val items = symbols.mapNotNull { decl ->
            val ann = decl.annotations.firstOrNull { it.shortName.asString() == "Route" } ?: return@mapNotNull null
            val path = ann.arguments.firstOrNull { it.name?.asString() == "path" }?.value as? String
                ?: return@mapNotNull null
            val fqn = decl.qualifiedName?.asString() ?: return@mapNotNull null
            Item(path, fqn, inferType(decl))
        }
        if (items.isEmpty()) return emptyList()

        val moduleId = options["routerModuleId"] ?: "App"
        val className = "Router_${moduleId}_Registry"
        val pkg = "com.deep.foresight.router.generated"

        codeGenerator.createNewFile(Dependencies(false), pkg, className, "kt").use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                w.write("package $pkg\n\n")
                w.write("import com.deep.foresight.router.core.RouteEntry\n")
                w.write("import com.deep.foresight.router.core.RouteRegistry\n")
                w.write("import com.deep.foresight.router.core.RouteType\n\n")
                w.write("class $className : RouteRegistry {\n")
                w.write("    override fun routes(): List<RouteEntry> = listOf(\n")
                items.forEach { item ->
                    w.write("        RouteEntry(\"${item.pattern}\", RouteType.${item.type}, \"${item.className}\"),\n")
                }
                w.write("    )\n")
                w.write("}\n")
            }
        }

        codeGenerator.createNewFileByPath(
            Dependencies(false),
            "META-INF/services/com.deep.foresight.router.core.RouteRegistry",
            ""
        ).use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { it.write("$pkg.$className\n") }
        }

        return emptyList()
    }

    private fun inferType(decl: KSClassDeclaration): String {
        val supers = decl.superTypes
            .mapNotNull { it.resolve().declaration.qualifiedName?.asString() }
            .toList()
        return when {
            supers.any { it.contains("Activity") } -> "ACTIVITY"
            supers.any { it.contains("Fragment") } -> "FRAGMENT"
            else -> "PROVIDER"
        }
    }
}

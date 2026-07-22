package com.deep.foresight.router.ksp

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import java.io.OutputStreamWriter

class RouteSymbolProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val options: Map<String, String>
) : SymbolProcessor {

    private data class Item(
        val pattern: String,
        val className: String,
        val type: String,
        val hostClassName: String?,
        val graphRoute: String?,
        val interceptors: List<String>,
        val fallback: String,
        val providerInterfaces: List<String>
    )

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val annotated = resolver
            .getSymbolsWithAnnotation("com.deep.foresight.router.annotation.Route")
            .toList()
        val classDecls = annotated.filterIsInstance<KSClassDeclaration>()
        val funcDecls = annotated.filterIsInstance<KSFunctionDeclaration>()
        if (classDecls.isEmpty() && funcDecls.isEmpty()) return emptyList()

        val items = buildList {
            classDecls.forEach { decl -> buildItem(decl, isFunction = false)?.let(::add) }
            funcDecls.forEach { decl -> buildItem(decl, isFunction = true)?.let(::add) }
        }
        if (items.isNotEmpty()) writeRootAndGroups(items)

        writeParamInjectors(resolver)
        return emptyList()
    }

    private fun buildItem(decl: KSDeclaration, isFunction: Boolean): Item? {
        val ann = decl.annotations.firstOrNull { it.shortName.asString() == "Route" } ?: return null
        val path = ann.arguments.firstOrNull { it.name?.asString() == "path" }?.value as? String ?: return null
        val fqn = decl.qualifiedName?.asString() ?: return null
        val hostType = ann.arguments.firstOrNull { it.name?.asString() == "host" }?.value as? KSType
        val hostFqn = hostType?.declaration?.qualifiedName?.asString()
        val hostClassName = if (hostFqn == null || hostFqn == "kotlin.Unit") null else hostFqn
        val graphRoute = (ann.arguments.firstOrNull { it.name?.asString() == "graphRoute" }?.value as? String)
            ?.takeIf { it.isNotEmpty() }
        val interceptors: List<String> = (ann.arguments
            .firstOrNull { it.name?.asString() == "interceptors" }?.value as? List<*>)
            ?.mapNotNull { (it as? KSType)?.declaration?.qualifiedName?.asString() }
            ?: emptyList()
        val fallback = ann.arguments.firstOrNull { it.name?.asString() == "fallback" }?.value as? String ?: ""
        val type = when {
            isFunction || hostClassName != null -> "COMPOSE"
            else -> inferTypeFromSupers(decl as KSClassDeclaration)
        }
        val providerInterfaces = if (type == "PROVIDER" && decl is KSClassDeclaration) {
            extractProviderInterfaces(decl)
        } else {
            emptyList()
        }
        return Item(path, fqn, type, hostClassName, graphRoute, interceptors, fallback, providerInterfaces)
    }

    private fun writeRootAndGroups(items: List<Item>) {
        val moduleId = options["routerModuleId"] ?: "App"
        val pkg = "com.deep.foresight.router.generated"
        val byGroup: Map<String, List<Item>> = items.groupBy { groupOf(it.pattern) }
        val groupClassByGroup = LinkedHashMap<String, String>()

        byGroup.forEach { (group, groupItems) ->
            val groupClass = "Router_${moduleId}_${sanitizeGroup(group)}_Group"
            groupClassByGroup[group] = "$pkg.$groupClass"
            codeGenerator.createNewFile(Dependencies(false), pkg, groupClass, "kt").use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                    w.write("package $pkg\n\n")
                    w.write("import com.deep.foresight.router.core.RouteEntry\n")
                    w.write("import com.deep.foresight.router.core.RouteGroup\n")
                    w.write("import com.deep.foresight.router.core.RouteType\n\n")
                    w.write("class $groupClass : RouteGroup {\n")
                    w.write("    override fun routes(): List<RouteEntry> = listOf(\n")
                    groupItems.forEach { item ->
                        val ic = item.interceptors.joinToString(", ") { "\"${it.escaped()}\"" }
                        val fb = if (item.fallback.isEmpty()) "null" else "\"${item.fallback.escaped()}\""
                        val host = item.hostClassName?.let { "\"${it.escaped()}\"" } ?: "null"
                        val gr = item.graphRoute?.let { "\"${it.escaped()}\"" } ?: "null"
                        val pi = item.providerInterfaces.joinToString(", ") { "\"${it.escaped()}\"" }
                        w.write("        RouteEntry(\"${item.pattern.escaped()}\", RouteType.${item.type}, \"${item.className.escaped()}\", hostClassName = $host, graphRoute = $gr, interceptorClassNames = listOf($ic), fallback = $fb, providerInterfaces = listOf($pi)),\n")
                    }
                    w.write("    )\n")
                    w.write("}\n")
                }
            }
        }

        val rootClass = "Router_${moduleId}_Root"
        codeGenerator.createNewFile(Dependencies(false), pkg, rootClass, "kt").use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                w.write("package $pkg\n\n")
                w.write("import com.deep.foresight.router.core.RouteRoot\n\n")
                w.write("class $rootClass : RouteRoot {\n")
                w.write("    override fun groups(): Map<String, String> = mapOf(\n")
                groupClassByGroup.forEach { (group, fqn) ->
                    w.write("        \"${group.escaped()}\" to \"${fqn.escaped()}\",\n")
                }
                w.write("    )\n")
                w.write("}\n")
            }
        }

        codeGenerator.createNewFileByPath(
            Dependencies(false),
            "META-INF/services/com.deep.foresight.router.core.RouteRoot",
            ""
        ).use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { it.write("$pkg.$rootClass\n") }
        }
    }

    private fun groupOf(pattern: String): String {
        val i = pattern.indexOf("://")
        val rest = if (i >= 0) pattern.substring(i + 3) else pattern
        val slash = rest.indexOf('/')
        return if (slash >= 0) rest.substring(0, slash) else rest
    }

    private fun sanitizeGroup(group: String): String =
        group.map { if (it.isLetterOrDigit() || it == '_') it else '_' }.joinToString("").ifEmpty { "root" }

    private fun writeParamInjectors(resolver: Resolver) {
        val paramProps = resolver
            .getSymbolsWithAnnotation("com.deep.foresight.router.annotation.Param")
            .filterIsInstance<KSPropertyDeclaration>()
            .toList()
        paramProps.groupBy { it.parentDeclaration as? KSClassDeclaration }.forEach { (owner, props) ->
            if (owner == null) return@forEach
            val ownerFqn = owner.qualifiedName?.asString() ?: return@forEach
            val ownerPkg = owner.packageName.asString()
            val ownerSimple = owner.simpleName.asString()
            codeGenerator.createNewFile(Dependencies(false), ownerPkg, "${ownerSimple}_ParamInjector", "kt").use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                    w.write("package $ownerPkg\n\n")
                    w.write("import android.os.Bundle\n")
                    w.write("import com.deep.foresight.router.ParamInjector\n\n")
                    w.write("class ${ownerSimple}_ParamInjector : ParamInjector {\n")
                    // Parcelable/Serializable 字段走 Bundle.getParcelable/getSerializable，
                    // 这两个无 Class 参数的重载在 API 33+ 标记 deprecated；统一压告警避免污染接入方构建。
                    w.write("    @Suppress(\"DEPRECATION\")\n")
                    w.write("    override fun inject(target: Any, extras: Bundle?) {\n")
                    w.write("        if (extras == null) return\n")
                    w.write("        val t = target as $ownerFqn\n")
                    props.forEach { p ->
                        val field = p.simpleName.asString()
                        val ann = p.annotations.first { it.shortName.asString() == "Param" }
                        val keyArg = ann.arguments.firstOrNull { it.name?.asString() == "name" }?.value as? String
                        val key = if (keyArg.isNullOrEmpty()) field else keyArg
                        w.write(readerLine(field, key, p.type.resolve()))
                    }
                    w.write("    }\n")
                    w.write("}\n")
                }
            }
        }
    }

    private fun readerLine(field: String, key: String, type: KSType): String {
        val decl = type.declaration
        basicReaderLine(field, key, decl.simpleName.asString())?.let { return it }
        val fqn = decl.qualifiedName?.asString() ?: decl.simpleName.asString()
        val supers: Set<String> = (decl as? KSClassDeclaration)
            ?.getAllSuperTypes()
            ?.mapNotNull { it.declaration.qualifiedName?.asString() }
            ?.toSet()
            ?: emptySet()
        return when {
            "android.os.Parcelable" in supers ->
                "        (extras.getParcelable<$fqn>(\"$key\"))?.let { t.$field = it }\n"
            "java.io.Serializable" in supers ->
                "        (extras.getSerializable(\"$key\") as? $fqn)?.let { t.$field = it }\n"
            else ->
                "        extras.getString(\"$key\")?.let { j -> com.deep.foresight.router.XbotRouter.deserializeParam(j, $fqn::class.java)?.let { t.$field = it } }\n"
        }
    }

    private fun basicReaderLine(field: String, key: String, typeName: String): String? = when (typeName) {
        "String" -> "        extras.getString(\"$key\")?.let { t.$field = it }\n"
        "Int" -> "        t.$field = extras.getInt(\"$key\", t.$field)\n"
        "Long" -> "        t.$field = extras.getLong(\"$key\", t.$field)\n"
        "Boolean" -> "        t.$field = extras.getBoolean(\"$key\", t.$field)\n"
        "Float" -> "        t.$field = extras.getFloat(\"$key\", t.$field)\n"
        "Double" -> "        t.$field = extras.getDouble(\"$key\", t.$field)\n"
        else -> null
    }

    private fun String.escaped() = replace("\\", "\\\\").replace("\"", "\\\"")

    private fun inferTypeFromSupers(decl: KSClassDeclaration): String {
        val supers = decl.superTypes
            .mapNotNull { it.resolve().declaration.qualifiedName?.asString() }
            .toList()
        return when {
            supers.any { it.contains("Activity") } -> "ACTIVITY"
            supers.any { it.contains("Fragment") } -> "FRAGMENT"
            else -> "PROVIDER"
        }
    }

    private fun extractProviderInterfaces(decl: KSClassDeclaration): List<String> {
        val ignored = setOf(
            "kotlin.Any",
            "java.lang.Object",
            "com.deep.foresight.router.core.IProvider",
            "com.deep.foresight.router.core.RouteHandlerProvider"
        )
        return decl.getAllSuperTypes()
            .mapNotNull { it.declaration.qualifiedName?.asString() }
            .filter { it !in ignored }
            .distinct()
            .toList()
    }
}

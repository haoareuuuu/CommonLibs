plugins {
    kotlin("jvm")
    id("maven-publish")
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
    withSourcesJar()
}

kotlin {
    jvmToolchain(11)
}

dependencies {
    implementation(libs.ksp.symbol.processing.api)
    implementation(project(":router:router-annotations"))

    testImplementation(libs.junit)
    testImplementation(libs.kctfork.ksp)
}

// kctfork 0.7.0 exposes its KSP test API behind @ExperimentalCompilerApi; opt in for the
// test source set so RouteProcessorTest can use symbolProcessorProviders/kspArgs/etc.
tasks.named<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>("compileTestKotlin") {
    compilerOptions {
        optIn.add("org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi")
    }
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["java"])
                groupId = "com.deep.foresight.common"
                artifactId = "router-ksp"
                version = "1.0.0"
            }
        }
        repositories {
            maven {
                url = uri("https://nexus.xbotgo.cn/repository/maven-releases/")
                isAllowInsecureProtocol = true
                credentials {
                    username = "develop"
                    password = "xvy+o>Pjw8~RHs?o,zB>"
                }
            }
        }
    }
}

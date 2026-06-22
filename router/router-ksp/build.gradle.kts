plugins {
    kotlin("jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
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

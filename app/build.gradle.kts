plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.deep.foresight.common"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.deep.foresight.common"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    // AGP 9 内置 Kotlin 不会自动把 KSP 生成资源接进 java 资源合并，
    // 按变体把生成的 META-INF/services 接进对应 sourceSet（debug/release 都覆盖）。
    listOf("debug", "release", "debugUnitTest").forEach { variant ->
        val srcSet = if (variant == "debugUnitTest") "testDebug" else variant
        val kspVariant = if (variant == "debugUnitTest") "debug" else variant // generated resources from debug can be used by testDebug
        sourceSets.named(srcSet) {
            resources.srcDir("build/generated/ksp/$kspVariant/resources")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.gson)                       // demo SerializationService 实现（router 本身不依赖）
    implementation(project(":router:router-runtime"))
    implementation(project(":router:router-compose"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    ksp(project(":router:router-ksp"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
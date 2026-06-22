plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.deep.foresight.router.compose"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    api(project(":router:router-runtime"))

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}

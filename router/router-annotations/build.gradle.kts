plugins {
    kotlin("jvm")
    `java-library`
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

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["java"])
                groupId = "com.deep.foresight.common"
                artifactId = "router-annotations"
                version = "1.1.0"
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

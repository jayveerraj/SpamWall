// What other apps (a dialer, a messaging app...) add to talk to SpamWall when it is installed.
// It brings the :rules engine too, so those apps can screen on their own when it isn't.
plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

group = "com.jayveerraj.spamwall"
version = providers.gradleProperty("spamwallVersion").get()

android {
    namespace = "com.jayveerraj.spamwall.client"
    compileSdk = 37

    defaultConfig {
        minSdk = 29
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = "client"
            afterEvaluate { from(components["release"]) }
        }
    }
}

dependencies {
    api(project(":rules"))
    implementation(libs.androidx.core.ktx)
}

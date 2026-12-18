// The rule engine, without any Android dependency, so SpamWall and other apps (a dialer or a
// messaging app) can all screen with the same rules, even when SpamWall itself isn't installed.
plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
    `maven-publish`
}

group = "com.jayveerraj.spamwall"
version = providers.gradleProperty("spamwallVersion").get()

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    withSourcesJar()
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// PublishedListsTest reads the repository's lists/ folder, so editing a list must re-run the tests.
tasks.withType<Test>().configureEach {
    inputs.dir(layout.projectDirectory.dir("../lists"))
        .withPropertyName("publishedLists")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

publishing {
    publications {
        register<MavenPublication>("maven") {
            artifactId = "rules"
            from(components["java"])
        }
    }
}

dependencies {
    testImplementation(libs.junit)
}

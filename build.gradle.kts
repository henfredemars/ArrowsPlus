plugins {
    java
}

group = "io.github.henfredemars"
version = providers.gradleProperty("pluginVersion").get()

val paperApiVersion = providers.gradleProperty("paperApiVersion").get()
val apiVersion = providers.gradleProperty("apiVersion").get()
val testBuild = providers.gradleProperty("testBuild").map { it.toBoolean() }.orElse(false).get()

// The test build gets its own output directory so it can never overwrite or be mistaken
// for the normal release jar.
if (testBuild) {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/test-build"))
}

repositories {
    maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc" }
    mavenCentral()
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")

    // Test-only: tests load PotionType constants on a plain JVM, so the Paper API
    // must be on the test runtime classpath (main code only compiles against it).
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

// Compile-time flag for the test-only build. Keeping it generated means the normal jar
// has TEST_BUILD hardcoded to false; see PlayerShots and test.sh.
val buildFlagsDir = layout.buildDirectory.dir("generated/sources/buildFlags/java")
val generateBuildFlags = tasks.register("generateBuildFlags") {
    val outputDir = buildFlagsDir
    val enabled = testBuild
    inputs.property("testBuild", enabled)
    outputs.dir(outputDir)
    doLast {
        val file = outputDir.get()
            .file("io/github/henfredemars/arrowsplus/BuildFlags.java")
            .asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package io.github.henfredemars.arrowsplus;\n" +
                "\n" +
                "final class BuildFlags {\n" +
                "    static final boolean TEST_BUILD = " + enabled + ";\n" +
                "\n" +
                "    private BuildFlags() {}\n" +
                "}\n"
        )
    }
}

sourceSets.main {
    java.srcDir(buildFlagsDir)
}

tasks.compileJava {
    dependsOn(generateBuildFlags)
    options.release.set(25)
    options.encoding = "UTF-8"
}

tasks.processResources {
    val props = mapOf("version" to project.version, "apiVersion" to apiVersion)
    inputs.properties(props)
    filesMatching("plugin.yml") { expand(props) }
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "512m"
}

tasks.jar {
    archiveFileName.set(if (testBuild) "ArrowsPlus-test.jar" else "ArrowsPlus.jar")
}

// Integration test harness plugin. It talks to the real server through public API only
// and is loaded alongside the plugin in the Docker test server started by test.sh.
val testHarness = sourceSets.create("testHarness") {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += output + compileClasspath
}

tasks.named<ProcessResources>("processTestHarnessResources") {
    val props = mapOf("version" to project.version, "apiVersion" to apiVersion)
    inputs.properties(props)
    filesMatching("plugin.yml") { expand(props) }
}

tasks.register<Jar>("testHarnessJar") {
    group = "verification"
    description = "Builds the integration test harness plugin."
    dependsOn(tasks.jar)
    archiveFileName.set("ArrowsPlusTestHarness.jar")
    from(testHarness.output)
}

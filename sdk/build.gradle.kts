plugins {
    id("com.android.library")
}

val verifyPublicApi = tasks.register<Exec>("verifyPublicApi") {
    group = "verification"
    description = "Compile and verify the frozen SDK API, constants and dependency boundary"
    val python = providers.gradleProperty("pythonExecutable").orElse(
        if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3")
    commandLine(python.get(), rootProject.file("tools/sdk_api.py"),
        "--java-home", System.getProperty("java.home"),
        "--android-jar", android.sdkDirectory.resolve("platforms/android-35/android.jar"))
}
tasks.matching { it.name == "check" || it.name == "preBuild" }.configureEach { dependsOn(verifyPublicApi) }

android {
    namespace = "tv.wanban.sdk"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

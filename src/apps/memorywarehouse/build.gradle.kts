plugins {
    id("com.android.library")
}

// 小应用是 Android library，不是 JVM jar；SDK 只 compileOnly，不打进 dex。
android {
    namespace = "tv.wanban.apps.memorywarehouse"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    compileOnly(project(path = ":sdk", configuration = "pinnedSdk"))
}

plugins { id("com.android.library") }
android {
    namespace = "tv.wanban.apps.platformprobe"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies { compileOnly(project(path = ":sdk", configuration = "pinnedSdk")) }

plugins { id("com.android.library") }
android {
    namespace = "tv.wanban.apps.cavetreasure"
    compileSdk = 35
    defaultConfig { minSdk = 23 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}
dependencies { compileOnly(project(":sdk")) }

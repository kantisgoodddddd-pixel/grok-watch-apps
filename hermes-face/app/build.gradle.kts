plugins { id("com.android.application") }
android {
    namespace = "com.kant.hermesface"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.kant.hermesface"
        minSdk = 33
        targetSdk = 34
        versionCode = 5
        versionName = "3.0"
    }
    buildTypes { release { isMinifyEnabled = true; isShrinkResources = false; signingConfig = signingConfigs.getByName("debug") } }
    androidResources { noCompress += listOf() }
}

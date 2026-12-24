plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "nl.nyrox.daily"
    compileSdk = 35
    defaultConfig { applicationId = "nl.nyrox.daily"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "1.0" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(files("libs/tsbridge.aar"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
}

plugins { id("com.android.application") }
android {
    namespace = "com.seanshaffer.phototoascii"
    compileSdk = 36
    useLibrary("android.test.runner")
    useLibrary("android.test.base")
    defaultConfig {
        applicationId = "com.seanshaffer.phototoascii"
        minSdk = 28
        targetSdk = 35
        versionCode = 5
        versionName = "0.5"
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
}

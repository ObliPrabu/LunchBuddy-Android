import java.util.Properties

plugins {
    id("com.android.application")
}

// Google sign-in needs Firebase's config file. Without it the app still builds
// and runs; the Google button just says it isn't set up yet.
if (file("google-services.json").takeIf { it.exists() }?.readText()?.contains("com.obliprabu.lunchbuddy") == true) {
    apply(plugin = "com.google.gms.google-services")
}

// The admin's address is kept out of the repo: put ADMIN_EMAIL=you@example.com
// in local.properties. Without it nobody is the admin.
val localProperties = Properties()
rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(localProperties::load)

android {
    buildFeatures {
        buildConfig = true
    }

    namespace = "com.obliprabu.lunchbuddy"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.obliprabu.lunchbuddy"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "ADMIN_EMAIL", "\"${localProperties.getProperty("ADMIN_EMAIL", "")}\"")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.13.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("com.google.android.material:material:1.14.0")
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // For Google's official sign-in button, logo included.
    implementation("com.google.android.gms:play-services-base:18.5.0")
    testImplementation("junit:junit:4.13.2")
}

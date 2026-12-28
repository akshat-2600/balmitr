plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
    id("com.google.dagger.hilt.android")
}

// The app can still build before a developer supplies their Firebase config.
val stagingHost = providers.gradleProperty("balmitrStagingHost").orNull
fun signingSecret(name: String) = providers.environmentVariable(name).orNull
    ?.takeIf { it.isNotBlank() } ?: error("Missing $name for staging release")

if (stagingHost != null) {
    require(stagingHost.length <= 253 && Regex("""(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}""").matches(stagingHost)) {
        "Supply a lowercase staging DNS hostname without scheme, port or path"
    }
    require(file("src/staging/google-services.json").isFile) { "Register org.balmitr.app.staging in Firebase first" }
}
if (file("google-services.json").exists() || stagingHost != null) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "org.balmitr.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.balmitr.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (stagingHost != null) create("rc") {
            val keyFile = file(signingSecret("BALMITR_STORE_FILE")).canonicalFile
            require(keyFile.isFile && !keyFile.toPath().startsWith(rootDir.parentFile.canonicalFile.toPath()))
            storeFile = keyFile
            storePassword = signingSecret("BALMITR_STORE_PASSWORD")
            keyAlias = signingSecret("BALMITR_KEY_ALIAS")
            keyPassword = signingSecret("BALMITR_KEY_PASSWORD")
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (stagingHost != null) signingConfig = signingConfigs.getByName("rc")
        }
    }
    flavorDimensions += "environment"
    productFlavors {
        if (stagingHost != null) create("staging") {
            dimension = "environment"
            applicationIdSuffix = ".staging"
            buildConfigField("String", "BASE_URL", "\"https://$stagingHost/api/v1/\"")
        }
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            val usbBackend = providers.gradleProperty("balmitrUsbBackend").orNull == "true"
            val host = if (usbBackend) "127.0.0.1" else "10.0.2.2"
            buildConfigField("String", "BASE_URL", "\"http://$host:8000/api/v1/\"")
        }
    }
    buildFeatures { buildConfig = true; compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

androidComponents {
    beforeVariants { variant ->
        variant.enable = when (variant.productFlavors.single().second) {
            "dev" -> variant.buildType == "debug"
            "staging" -> variant.buildType == "release"
            else -> false
        }
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:34.1.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    kapt("androidx.room:room-compiler:2.7.2")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-moshi:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.google.dagger:hilt-android:2.52")
    kapt("com.google.dagger:hilt-compiler:2.52")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.room:room-testing:2.7.2")
}

kapt { correctErrorTypes = true }

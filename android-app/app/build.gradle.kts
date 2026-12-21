import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Play Store builds are signed with the upload key in key.properties (never
// committed). Without it, builds use the test key, which every CI build
// shares, so each APK installs over the last one.
val keyProperties = Properties().apply {
    val file = rootProject.file("key.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

/** A build setting from -Pname=value (CI passes secrets this way); "" if unset. */
fun setting(name: String): String = (project.findProperty(name) as String?)?.trim() ?: ""

/** As a Java string literal for buildConfigField. */
fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.readalarm.readalarm"
    compileSdk = 35

    defaultConfig {
        // The same id as the Flutter app, so this installs over it as an
        // update and keeps the user's books, alarms and settings.
        applicationId = "com.readalarm.readalarm"
        minSdk = 24
        targetSdk = 35
        // Above every Flutter build (whose per-ABI APKs used 1000-4000+).
        versionCode = 10007
        versionName = "1.0.7"

        // The diagnostics APK (-Pdiagnostics=true): a "Generate Report" bar
        // on every screen.
        buildConfigField("boolean", "DIAGNOSTICS", (setting("diagnostics") == "true").toString())

        // A free Premium trial of this many days, from the first time this
        // build is opened (-PtrialDays=0 for none).
        buildConfigField("int", "TRIAL_DAYS", (setting("trialDays").toIntOrNull() ?: 7).toString())

        // readalarm.net (server/): alarms are sent there, and it pushes
        // when one is due.
        buildConfigField("String", "API_URL", quoted(setting("readalarmApiUrl").ifEmpty { "https://readalarm.net" }))
        buildConfigField("String", "API_KEY", quoted(setting("readalarmApiKey")))

        // AdMob: Google's test ids unless the real ones are given.
        manifestPlaceholders["admobAppId"] = setting("admobAppId").ifEmpty { "ca-app-pub-3940256099942544~3347511713" }
        buildConfigField("String", "ADMOB_BANNER", quoted(setting("admobBannerId").ifEmpty { "ca-app-pub-3940256099942544/9214589741" }))
        buildConfigField("String", "ADMOB_INTERSTITIAL", quoted(setting("admobInterstitialId").ifEmpty { "ca-app-pub-3940256099942544/1033173712" }))

        // Firebase starts from these resources (what google-services.json
        // would generate). Without them there's no push.
        if (setting("firebaseAppId").isNotEmpty()) {
            resValue("string", "google_app_id", setting("firebaseAppId"))
            resValue("string", "google_api_key", setting("firebaseApiKey"))
            resValue("string", "project_id", setting("firebaseProjectId"))
            resValue("string", "gcm_defaultSenderId", setting("firebaseSenderId"))
        }
    }

    signingConfigs {
        create("test") {
            storeFile = file("test-signing.p12")
            storeType = "PKCS12"
            storePassword = "readalarm-test"
            keyAlias = "test"
            keyPassword = "readalarm-test"
        }
        if (keyProperties.isNotEmpty()) {
            create("upload") {
                storeFile = file(keyProperties.getProperty("storeFile"))
                storePassword = keyProperties.getProperty("storePassword")
                keyAlias = keyProperties.getProperty("keyAlias")
                keyPassword = keyProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("test")
            // Not shrunk: R8 once stripped classes created by reflection
            // (WorkManager's database) and the app crashed at start.
            isMinifyEnabled = false
        }
        debug {
            signingConfig = signingConfigs.getByName("test")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        // java.time on Android 7.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Alarms: the watchdog and server retries.
    implementation("androidx.work:work-runtime:2.10.0")
    // Push from readalarm.net.
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    // Premium and ads.
    implementation("com.android.billingclient:billing-ktx:7.1.1")
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.1.0")
    // Books: PDF text, EPUB (HTML) text.
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("org.jsoup:jsoup:1.18.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

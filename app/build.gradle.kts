plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

// The original application ID remains the default for upgrades with the original key.
// The standalone release uses a new ID so Android can keep 2.0 and 2.1 installed.
val weaningPreview = providers.gradleProperty("weaningPreview").orNull == "true"
val standalone = providers.gradleProperty("mouselabStandalone").orNull == "true"
val offlineOnly = providers.gradleProperty("mouselabOffline").orNull == "true"

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = if (standalone) "com.aistudio.mouselab.krxpzm.v22" else "com.aistudio.mouselab.krxpzm"
        minSdk = 26
        targetSdk = 36
        versionCode = rootProject.file("tablet-version.txt").readText().trim().toInt().also { require(it in 4..2100000000) }
        versionName = "2.3"
        buildConfigField("boolean", "OFFLINE_ONLY", offlineOnly.toString())
        buildConfigField("boolean", "GEMINI_ENABLED", (!offlineOnly && !standalone).toString())
        buildConfigField("boolean", "STANDALONE", standalone.toString())

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("standaloneRelease") {
            storeFile = System.getenv("MOUSELAB_SIGNING_STORE")?.let { file(it) }
            storeType = "JKS"
            storePassword = System.getenv("MOUSELAB_SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("MOUSELAB_SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("MOUSELAB_SIGNING_KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            if (weaningPreview) applicationIdSuffix = ".weaningtrial"
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = false
            if (standalone && !System.getenv("MOUSELAB_SIGNING_STORE").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("standaloneRelease")
            } else if (!standalone) {
                signingConfig = signingConfigs.getByName("debugConfig")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            val localRepo = file("/home/appuser/.m2/repository")
            if (localRepo.exists()) {
                it.systemProperty("maven.repo.local", localRepo.absolutePath)
                it.systemProperty("robolectric.dependency.repo.url", localRepo.toURI().toString())
                it.systemProperty("robolectric.dependency.repo.id", "local")
            }
        }
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.appcheck.debug)
    implementation(libs.firebase.appcheck.recaptcha)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
}

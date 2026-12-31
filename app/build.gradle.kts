plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
}

android {
  namespace = "com.nishantkumar.muzik"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.nishantkumar.muzik"
    minSdk = 24
    targetSdk = 36
    versionCode = 13
    versionName = "1.8.1"
    // Store-safe mode (Play Store build): local library + Bridge + player
    // only; unlicensed catalog streaming/downloads compiled off.
    // Build with: ./gradlew bundleRelease -PmuzikStoreSafe=true
    val storeSafe = (project.findProperty("muzikStoreSafe") as? String)?.toBoolean() ?: false
    buildConfigField("boolean", "STORE_SAFE_MODE", storeSafe.toString())
    // MuZik backend API (server/ Node + MongoDB Atlas). Empty = disabled.
    // CI injects from GitHub secret MUZIK_API_BASE_URL (see docs/MONGODB_SETUP.md).
    val apiBaseUrl = System.getenv("MUZIK_API_BASE_URL") ?: ""
    buildConfigField("String", "MUZIK_API_BASE_URL", "\"" + apiBaseUrl + "\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Release signing (Phase 4): permanent upload keystore via env vars.
      // CI decodes MUZIK_KEYSTORE_BASE64 secret and exports KEYSTORE_PATH,
      // MUZIK_KEYSTORE_PASSWORD, MUZIK_KEY_ALIAS, MUZIK_KEY_PASSWORD.
      // Without them: debug-key fallback with loud log, NOT for distribution.
      val keystorePath = System.getenv("KEYSTORE_PATH")
      val storePass = System.getenv("MUZIK_KEYSTORE_PASSWORD") ?: System.getenv("STORE_PASSWORD")
      val keyPass = System.getenv("MUZIK_KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD")
      if (keystorePath != null && storePass != null && keyPass != null) {
        signingConfig = signingConfigs.create("release").apply {
          storeFile = file(keystorePath)
          storePassword = storePass
          keyAlias = System.getenv("MUZIK_KEY_ALIAS") ?: System.getenv("KEY_ALIAS") ?: "muzik-upload"
          keyPassword = keyPass
        }
        println("MuZik: release signed with permanent upload keystore")
      } else {
        println("MuZik WARNING: no release keystore env vars - debug-signed, do not distribute")
        signingConfig = signingConfigs.getByName("debug")
      }
    }
    debug {
      // Uses Android's auto-generated debug signing — works on all machines and CI
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.auth)
  implementation(libs.firebase.database)
  implementation(libs.firebase.firestore)
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.media)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.zxing.core)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}

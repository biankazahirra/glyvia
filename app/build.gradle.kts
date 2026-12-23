import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.ksp)
}

android {
  namespace = "app.glyvia"
  compileSdk = 36

  defaultConfig {
    applicationId = "app.glyvia"
    minSdk = 31
    targetSdk = 36
    versionCode = 1
    versionName = "0.2.0"

    fun cloudProperty(name: String): String {
      val fromEnv = providers.environmentVariable(name).orNull
      if (!fromEnv.isNullOrBlank()) return fromEnv
      val file = rootProject.file("local.properties")
      if (!file.exists()) return ""
      val props = Properties()
      file.inputStream().use { props.load(it) }
      return props.getProperty(name, "")
    }
    fun quoted(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    buildConfigField("String", "SUPABASE_URL", quoted(cloudProperty("SUPABASE_URL")))
    buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", quoted(cloudProperty("SUPABASE_PUBLISHABLE_KEY")))
    buildConfigField("String", "FIREBASE_API_KEY", quoted(cloudProperty("FIREBASE_API_KEY")))
    buildConfigField("String", "FIREBASE_APP_ID", quoted(cloudProperty("FIREBASE_APP_ID")))
    buildConfigField("String", "FIREBASE_PROJECT_ID", quoted(cloudProperty("FIREBASE_PROJECT_ID")))
    buildConfigField("String", "FIREBASE_GCM_SENDER_ID", quoted(cloudProperty("FIREBASE_GCM_SENDER_ID")))
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.viewmodel.ktx)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  implementation(libs.vico.compose.m3)
  implementation(libs.firebase.messaging)
  ksp(libs.androidx.room.compiler)

  debugImplementation(libs.androidx.compose.ui.tooling)

  testImplementation(libs.junit)
  testImplementation(libs.org.json)
}




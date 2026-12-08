plugins {
    alias(libs.plugins.android.application)
}

val urlApi = (project.findProperty("sgr.api") as String?) ?: "https://34-238-129-191.sslip.io/api/"

android {
    namespace = "com.sgr.movil"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.sgr.movil"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "API_URL", "\"$urlApi\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation("com.github.f0ris.sweetalert:library:1.6.2")
    implementation("com.android.volley:volley:1.2.1")
}

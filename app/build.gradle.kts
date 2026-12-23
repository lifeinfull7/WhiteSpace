plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNum = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.local.liubai"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.local.liubai"
        minSdk = 26
        targetSdk = 34
        versionCode = buildNum + 1
        versionName = "1.0.$buildNum"
    }

    signingConfigs {
        create("release") {
            storeFile = file("liubai.jks")
            storePassword = "liubai_fixed_key"
            keyAlias = "liubai"
            keyPassword = "liubai_fixed_key"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.activity:activity-ktx:1.9.1")
}


plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.argai.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.argai.app"

        minSdk = 29
        targetSdk = 35

        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {

    // ANDROID
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")

    // MATERIAL DESIGN
    implementation("com.google.android.material:material:1.12.0")

    // COROUTINES
    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0"
    )

    // LIFECYCLE
    implementation(
        "androidx.lifecycle:lifecycle-runtime-ktx:2.8.7"
    )

    // CONEXIONES HTTP PARA LAS IA
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation("org.eclipse.jgit:org.eclipse.jgit:6.10.0.202406032230-r")
    
implementation("org.slf4j:slf4j-nop:2.0.13")

    // TESTS
    testImplementation("junit:junit:4.13.2")

    androidTestImplementation(
        "androidx.test.ext:junit:1.2.1"
    )

    androidTestImplementation(
        "androidx.test.espresso:espresso-core:3.6.1"
    )
}

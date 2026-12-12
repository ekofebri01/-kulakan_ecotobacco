plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.aistudio.ecotobacco.kfzqw"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.aistudio.ecotobacco.kfzqw"
        minSdk = 24
        targetSdk = 34
        versionCode = 28
        versionName = "5.6"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        manifestPlaceholders["appAuthRedirectScheme"] = "com.aistudio.ecotobacco.kfzqw"
        buildConfigField("String", "GOOGLE_OAUTH_CLIENT_ID", "\"\"")
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            signingConfig = signingConfigs.getByName("debugConfig")
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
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
        freeCompilerArgs += listOf(
            "-P",
            "plugin:androidx.compose.compiler.plugins.kotlin:suppressKotlinVersionCompatibilityCheck=1.9.23"
        )
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    val changelogOutDir = layout.buildDirectory.dir("generated/source/changelog/kotlin")
    sourceSets.getByName("main").kotlin.srcDir(changelogOutDir)
}

val generateChangelogSource by tasks.registering {
    val changelogFile = rootProject.file("CHANGELOG.md")
    val outputDir = layout.buildDirectory.dir("generated/source/changelog/kotlin")

    inputs.file(changelogFile).optional()
    outputs.dir(outputDir)

    doLast {
        val rawText = if (changelogFile.exists()) {
            changelogFile.readText(Charsets.UTF_8)
        } else {
            ""
        }

        fun escapeKotlinString(value: String): String = buildString(value.length + 32) {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '$' -> append("\\$")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
        }

        val chunks = if (rawText.isEmpty()) {
            listOf("")
        } else {
            rawText.chunked(12000)
        }

        val targetFile = outputDir.get().file("com/aistudio/ecotobacco/kfzqw/ui/GeneratedChangelogData.kt").asFile
        targetFile.parentFile.mkdirs()

        val sourceCode = buildString {
            appendLine("package com.aistudio.ecotobacco.kfzqw.ui")
            appendLine()
            appendLine("internal object GeneratedChangelogData {")
            appendLine("    val RAW_MARKDOWN: String = buildString {")
            for (chunk in chunks) {
                append("        append(\"")
                append(escapeKotlinString(chunk))
                appendLine("\")")
            }
            appendLine("    }")
            appendLine("}")
        }
        targetFile.writeText(sourceCode, Charsets.UTF_8)
    }
}

tasks.configureEach {
    if (name == "preBuild" || name.startsWith("ksp") || (name.startsWith("compile") && name.endsWith("Kotlin"))) {
        dependsOn(generateChangelogSource)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation("com.google.android.material:material:1.11.0")

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Moshi & OkHttp
    implementation(libs.moshi.kotlin)
    ksp(libs.moshi.kotlin.codegen)
    implementation(libs.okhttp)
    implementation(libs.logging.interceptor)

    // AppAuth & MLKit & Coil
    implementation(libs.appauth)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.document.scanner)
    implementation(libs.coil.compose)

    // Firebase & Auth
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.kotlinx.coroutines.play.services)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

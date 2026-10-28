import org.gradle.api.GradleException

import io.gitlab.arturbosch.detekt.Detekt

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    id("com.google.dagger.hilt.android")
    id("io.gitlab.arturbosch.detekt")
    id("org.jlleitschuh.gradle.ktlint")
}

android {
    namespace = "com.diabb.precioustracker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.diabb.precioustracker"
        minSdk = 34
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"
    }

    androidResources {
        localeFilters += listOf("en", "fr")
    }

    signingConfigs {
        create("release") {
            // Signature release optionnelle : si KEYSTORE_PATH est défini (build local
            // pour release GitHub), on signe avec le keystore de production. Sinon
            // (build F-Droid / CI), l'APK release est généré non signé (reproductible
            // sans secret). F-Droid signe lui-même l'APK avec sa propre clé.
            System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }?.let { path ->
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("KEY_ALIAS") ?: ""
                keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Signer avec le keystore release si configuré (env vars).
            // Sans keystore : échec explicite uniquement à l'exécution d'une tâche release
            // (jamais de repli silencieux sur la clé debug, qui risquerait de publier
            // un APK non déployable en mise à jour).
            val releaseSigning = signingConfigs.getByName("release")
            signingConfig = releaseSigning
            gradle.taskGraph.whenReady {
                val isReleaseTask = allTasks.any {
                    it.name.contains("Release", ignoreCase = true)
                }
                if (isReleaseTask && releaseSigning.storeFile == null) {
                    throw GradleException(
                        "Build release sans keystore : définissez KEYSTORE_PATH, KEYSTORE_PASSWORD, " +
                            "KEY_ALIAS et KEY_PASSWORD (ou utilisez assembleDebug)."
                    )
                }
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    useLibrary("wear-sdk")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    autoCorrect = true
    ignoreFailures = false
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = "17"
    reports {
        html.required.set(true)
        html.outputLocation.set(file("$rootDir/config/detekt/report.html"))
        txt.required.set(true)
        txt.outputLocation.set(file("$rootDir/config/detekt/report.txt"))
    }
}

tasks.withType<Test>().configureEach {
    val java21Launcher =
        javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(21))
        }
    javaLauncher.set(java21Launcher)
}

ktlint {
    android.set(true)
    outputToConsole.set(true)
    ignoreFailures.set(false)
    filter {
        exclude { element -> element.file.path.contains("generated/") }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.core.splashscreen)
    implementation(libs.protolayout)
    implementation(libs.protolayout.material3)
    implementation(libs.tiles)
    implementation(libs.watchface.complications.data.source.ktx)
    implementation(libs.wear.core)
    implementation(libs.wear.compose.navigation)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.ui.test.junit4)
    debugImplementation(libs.tiles.renderer)
    debugImplementation(libs.tiles.tooling)
    debugImplementation(libs.tiles.tooling.preview)
    debugImplementation(libs.ui.test.manifest)
    debugImplementation(libs.ui.tooling)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.wear.tooling.preview)
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.compose.material.icons.extended)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.work:work-testing:2.11.2")
    androidTestImplementation("io.mockk:mockk-android:1.14.11")
    implementation(libs.work.runtime.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.concurrent.futures.ktx)
    implementation(libs.timber)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)
}

import io.gitlab.arturbosch.detekt.Detekt
import org.gradle.api.GradleException
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Internal
import org.gradle.process.CommandLineArgumentProvider

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.kover)
}

android {
    namespace = "com.diabb.precioustracker"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.diabb.precioustracker"
        minSdk = 34
        targetSdk = 35
        versionCode = 10
        versionName = "2.2.0"
    }

    androidResources {
        localeFilters += listOf("en", "fr")
    }

    signingConfigs {
        create("release") {
            System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }?.let { path ->
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("KEY_ALIAS") ?: ""
                keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            if (project.findProperty("enableCoverage") == "true") {
                enableUnitTestCoverage = true
            }
        }
        release {
            optimization {
                enable = true
            }
            val releaseSigning = signingConfigs.getByName("release")
            signingConfig = releaseSigning
            val hasReleaseKeystore = releaseSigning.storeFile != null
            val checkReleaseSigning = tasks.register("checkReleaseSigning") {
                group = "verification"
                description = "Verifies release signing keystore configuration and validity before building release artifacts."
                doLast {
                    if (!hasReleaseKeystore) {
                        throw GradleException(
                            "Build release sans keystore : définissez KEYSTORE_PATH, KEYSTORE_PASSWORD, " +
                                "KEY_ALIAS et KEY_PASSWORD (ou utilisez assembleDebug).",
                        )
                    }
                    val keystorePath = releaseSigning.storeFile!!.absolutePath
                    val keystorePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
                    val keytoolResult = providers.exec {
                        commandLine(
                            "keytool", "-list",
                            "-keystore", keystorePath,
                            "-storepass", keystorePassword,
                        )
                        isIgnoreExitValue = true
                    }.result.get()
                    if (keytoolResult.exitValue != 0) {
                        throw GradleException(
                            "Keystore invalide ou mot de passe incorrect : keytool -list a échoué sur $keystorePath. " +
                                "Vérifiez KEYSTORE_PATH et KEYSTORE_PASSWORD.",
                        )
                    }
                }
            }
            val releaseSigningTasks = setOf(
                "packageRelease",
                "assembleRelease",
                "bundleRelease",
                "validateSigningRelease",
            )
            tasks.matching { it.name in releaseSigningTasks }.configureEach {
                dependsOn(checkReleaseSigning)
            }
            proguardFiles("proguard-rules.pro")
        }
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-staging"
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isProfileable = true
            matchingFallbacks += listOf("release")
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

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/*.version",
                "DebugProbesKt.bin",
            )
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        getByName("test").assets.directories.add("$projectDir/schemas")
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    autoCorrect = false
    ignoreFailures = false
}

val java21Launcher =
    javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    }

tasks.withType<Detekt>().configureEach {
    jvmTarget = "17"
    jdkHome.set(java21Launcher.map { it.metadata.installationPath })
    reports {
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.file("reports/detekt/report.html"))
        txt.required.set(true)
        txt.outputLocation.set(layout.buildDirectory.file("reports/detekt/report.txt"))
    }
}

val robolectricSdk34 =
    configurations.create("robolectricSdk34") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }

val robolectricDepsDir = layout.buildDirectory.dir("robolectric-deps")

val syncRobolectricSdk =
    tasks.register<Sync>("syncRobolectricSdk") {
        group = "verification"
        description = "Copies Robolectric SDK 34 jar resolved by Gradle for offline unit tests."
        from(robolectricSdk34)
        into(robolectricDepsDir)
    }

private class RobolectricOfflineArgs(
    @get:Internal
    val depsDir: Provider<Directory>,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf(
        "-Drobolectric.offline=true",
        "-Drobolectric.dependency.dir=${depsDir.get().asFile.absolutePath}",
    )
}

tasks.withType<Test>().configureEach {
    javaLauncher.set(java21Launcher)
    dependsOn(syncRobolectricSdk)
    jvmArgumentProviders.add(RobolectricOfflineArgs(robolectricDepsDir))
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
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.navigation3)
    implementation(libs.wear.compose.ui.tooling)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.ui.tooling.preview)
    implementation(libs.core.splashscreen)
    implementation(libs.profileinstaller)
    implementation(libs.protolayout)
    implementation(libs.protolayout.material3)
    implementation(libs.tiles)
    // preference-1.1.0 est tiré transitivement par watchface-complications-data mais jamais
    // référencé par les classes utilisées (UI de config legacy des complications) : exclu.
    implementation(libs.watchface.complications.data.source.ktx) {
        exclude(group = "androidx.preference", module = "preference")
    }
    implementation(libs.work.runtime.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.concurrent.futures.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.timber)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // Debug (LeakCanary opt-in via -PenableLeakCanary=true to avoid 200ms GC pauses on Wear OS)
    debugImplementation(libs.ui.tooling)
    debugImplementation(libs.ui.test.manifest)
    if (project.findProperty("enableLeakCanary") == "true") {
        debugImplementation(libs.leakcanary.android)
    }

    // Unit & Robolectric Compose UI tests
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    robolectricSdk34(libs.robolectricSdk34)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.work.testing)

    // Instrumented (on-device) smoke tests
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.junit)
}

kover {
    reports {
        total {
            xml {
                onCheck = true
                xmlFile = layout.buildDirectory.file("reports/kover/report.xml").get().asFile
            }
            html {
                onCheck = true
                outputDir = layout.buildDirectory.dir("reports/kover/html").get().asFile
            }
            verify {
                rule("Minimal line coverage") {
                    minBound(70)
                }
            }
        }
    }
}

// Garde-fou : interdit la distribution des builds staging (signés clé debug).
// Seul assembleStaging est autorisé (CI R8 check + mesures de perf locales).
val forbiddenStagingTasks = setOf(
    "bundleStaging",
    "publishStaging",
    "publishStagingPublication",
    "publishAllPublicationsToMavenRepository",
)
tasks.matching { it.name in forbiddenStagingTasks }.configureEach {
    doLast {
        throw GradleException(
            "Build staging interdit : les builds staging sont signés avec la clé debug et ne doivent " +
                "jamais être publiés. Utilisez assembleRelease pour la distribution (voir CONTRIBUTING.md).",
        )
    }
}

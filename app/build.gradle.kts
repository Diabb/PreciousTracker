import io.gitlab.arturbosch.detekt.Detekt
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.Directory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.process.CommandLineArgumentProvider
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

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
        targetSdk = 36
        versionCode = 13
        versionName = "2.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
        }
        release {
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.getByName("release")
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
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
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
    androidTestImplementation(libs.junit)
}

kover {
    reports {
        filters {
            excludes {
                packages(
                    "dagger.hilt.internal.aggregatedroot.codegen",
                    "hilt_aggregated_deps",
                    "com.diabb.precioustracker.core.di",
                )
                classes(
                    "*.BuildConfig",
                    "*.R",
                    "*.R$*",
                    "*_Factory",
                    "*_Factory$*",
                    "*_MembersInjector",
                    "*_HiltModules*",
                    "Hilt_*",
                    "*_Impl",
                    "*_Impl$*",
                    "*ComposableSingletons*",
                )
                annotatedBy(
                    "androidx.compose.ui.tooling.preview.Preview",
                    "androidx.wear.compose.ui.tooling.preview.WearPreviewDevices",
                )
            }
        }
        variant("debug") {
            verify {
                rule("Minimal line coverage") {
                    minBound(58)
                }
            }
        }
    }
}

abstract class CheckReleaseSigningTask : DefaultTask() {
    @get:Inject
    abstract val execOperations: ExecOperations

    @get:Input
    @get:Optional
    abstract val keystorePath: Property<String>

    @get:Internal
    abstract val keystorePassword: Property<String>

    @get:Input
    @get:Optional
    abstract val keyAlias: Property<String>

    @get:Internal
    abstract val keyPassword: Property<String>

    @TaskAction
    fun verify() {
        val path = keystorePath.orNull?.takeIf { it.isNotBlank() }
        val storePass = keystorePassword.orNull?.takeIf { it.isNotBlank() }
        val alias = keyAlias.orNull?.takeIf { it.isNotBlank() }
        val keyPass = keyPassword.orNull?.takeIf { it.isNotBlank() }
        if (path == null || storePass == null || alias == null || keyPass == null) {
            throw GradleException(
                "Build release sans keystore complet : définissez KEYSTORE_PATH, KEYSTORE_PASSWORD, " +
                    "KEY_ALIAS et KEY_PASSWORD (ou utilisez assembleDebug).",
            )
        }
        val keystoreFile = File(path)
        if (!keystoreFile.isFile) {
            throw GradleException("Fichier keystore introuvable : $path")
        }
        val javaHome = System.getProperty("java.home")
        val isWindows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
        val keytoolCandidate = File(javaHome, if (isWindows) "bin/keytool.exe" else "bin/keytool")
        val keytoolExe = if (keytoolCandidate.isFile) keytoolCandidate.absolutePath else "keytool"
        val output = ByteArrayOutputStream()
        val result = execOperations.exec {
            commandLine(
                keytoolExe,
                "-list",
                "-keystore",
                keystoreFile.absolutePath,
                "-alias",
                alias,
                "-storepass:env",
                "KEYSTORE_PASSWORD",
            )
            environment("KEYSTORE_PASSWORD", storePass)
            standardOutput = output
            errorOutput = output
            isIgnoreExitValue = true
        }
        if (result.exitValue != 0) {
            throw GradleException(
                "Keystore invalide, alias '$alias' introuvable ou mot de passe incorrect : " +
                    "keytool -list a échoué sur $path.",
            )
        }
    }
}

val checkReleaseSigning = tasks.register<CheckReleaseSigningTask>("checkReleaseSigning") {
    group = "verification"
    description = "Verifies release signing keystore configuration and validity before building release artifacts."
    keystorePath.set(providers.environmentVariable("KEYSTORE_PATH"))
    keystorePassword.set(providers.environmentVariable("KEYSTORE_PASSWORD"))
    keyAlias.set(providers.environmentVariable("KEY_ALIAS"))
    keyPassword.set(providers.environmentVariable("KEY_PASSWORD"))
    outputs.upToDateWhen { false }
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

// Garde-fou : interdit la génération de bundles staging (signés clé debug).
// Seul assembleStaging est autorisé (CI R8 check + mesures de perf locales).
val forbiddenStagingTasks = setOf(
    "bundleStaging",
    "packageStagingBundle",
    "signStagingBundle",
)
tasks.matching { it.name in forbiddenStagingTasks }.configureEach {
    doFirst {
        throw GradleException(
            "Bundle staging interdit : les builds staging sont signés avec la clé debug et ne doivent " +
                "jamais être publiés. Utilisez assembleRelease / bundleRelease pour la distribution (voir CONTRIBUTING.md).",
        )
    }
}

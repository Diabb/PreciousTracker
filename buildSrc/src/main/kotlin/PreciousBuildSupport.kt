import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.toolchain.JavaLauncher
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.gradle.process.CommandLineArgumentProvider
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

class RobolectricOfflineArgs(
    @get:Internal
    val depsDir: Provider<Directory>,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf(
        "-Drobolectric.offline=true",
        "-Drobolectric.dependency.dir=${depsDir.get().asFile.absolutePath}",
    )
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

fun Project.configureOfflineRobolectric(java21Launcher: Provider<JavaLauncher>) =
    configurations.create("robolectricSdk34") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }.also { robolectricSdk34 ->
        val robolectricDepsDir = layout.buildDirectory.dir("robolectric-deps")
        val syncRobolectricSdk = tasks.register<Sync>("syncRobolectricSdk") {
            group = "verification"
            description = "Copies Robolectric SDK 34 jar resolved by Gradle for offline unit tests."
            from(robolectricSdk34)
            into(robolectricDepsDir)
        }
        val parallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2)
        tasks.withType<Test>().configureEach {
            javaLauncher.set(java21Launcher)
            dependsOn(syncRobolectricSdk)
            jvmArgumentProviders.add(RobolectricOfflineArgs(robolectricDepsDir))
            maxParallelForks = parallelForks
        }
    }

fun Project.registerReleaseSigningGuardrail() {
    val checkReleaseSigning = tasks.register<CheckReleaseSigningTask>("checkReleaseSigning") {
        group = "verification"
        description = "Verifies release signing keystore configuration and validity before building release artifacts."
        keystorePath.set(
            providers.environmentVariable("KEYSTORE_PATH")
                .orElse(providers.gradleProperty("android.injected.signing.store.file")),
        )
        keystorePassword.set(
            providers.environmentVariable("KEYSTORE_PASSWORD")
                .orElse(providers.gradleProperty("android.injected.signing.store.password")),
        )
        keyAlias.set(
            providers.environmentVariable("KEY_ALIAS")
                .orElse(providers.gradleProperty("android.injected.signing.key.alias")),
        )
        keyPassword.set(
            providers.environmentVariable("KEY_PASSWORD")
                .orElse(providers.gradleProperty("android.injected.signing.key.password")),
        )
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
}

fun Project.registerForbiddenStagingGuardrail() {
    // Staging builds use the debug key and must never be bundled for public distribution.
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
}

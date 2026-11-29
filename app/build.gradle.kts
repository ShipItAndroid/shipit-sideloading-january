import java.io.FileInputStream
import java.security.KeyStore
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.shipit.demo"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.shipit.sideloadingjanuary"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    flavorDimensions += "state"
    productFlavors {
        create("broken") {
            dimension = "state"
            applicationIdSuffix = ".broken"
            resValue("string", "app_name", "Key Check (broken)")
        }
        create("fixed") {
            dimension = "state"
            applicationIdSuffix = ".fixed"
            resValue("string", "app_name", "Key Check (fixed)")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

/**
 * Writes registration.json for the "fixed" flavor. It stands in for
 * the registration record in the Android Developer Console: the
 * release key the team already registered, plus the key the tester
 * build is actually signed with (the console lets you add multiple
 * signing keys per package). The fingerprint is read from the same
 * keystore Gradle signs the APK with, so it cannot drift.
 */
abstract class RegistrationRecordTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val keystore: RegularFileProperty

    @get:Internal
    abstract val storePassword: Property<String>

    @get:Input
    abstract val keyAlias: Property<String>

    @get:Input
    abstract val packageName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val keystoreFile = keystore.get().asFile
        val password = storePassword.get().toCharArray()
        val store = KeyStore.getInstance(keystoreFile, password)
        val alias = keyAlias.get()
        val cert = store.getCertificate(alias)
            ?: error("No certificate for alias $alias")
        val sha256 = MessageDigest
            .getInstance("SHA-256")
            .digest(cert.encoded)
            .joinToString(":") { "%02X".format(it) }
        val json = """
            {
              "packageName": "${packageName.get()}",
              "keys": [
                {
                  "label": "Release key (demo placeholder)",
                  "sha256": "$RELEASE_KEY_PLACEHOLDER"
                },
                {
                  "label": "Tester build key (added to registration)",
                  "sha256": "$sha256"
                }
              ]
            }
        """.trimIndent()
        val outputFile = outputDir.get().file("registration.json")
        outputFile.asFile.writeText(json + "\n")
    }

    companion object {
        // Not a real key. Same placeholder as
        // app/src/broken/assets/registration.json.
        const val RELEASE_KEY_PLACEHOLDER =
            "D3:4F:0B:7A:19:C2:5E:88:A1:6D:F0:3C:92:47:BE:15:" +
                "6A:E8:01:D9:73:2B:C4:5F:08:9E:B6:21:4D:F7:3A:C0"
    }
}

androidComponents {
    onVariants(selector().withFlavor("state" to "fixed")) { variant ->
        val buildType = variant.buildType!!
        val signing = android.buildTypes
            .getByName(buildType)
            .signingConfig
            ?: android.signingConfigs.getByName("debug")
        val variantName = variant.name
            .replaceFirstChar { it.uppercase() }
        val taskName = "generate${variantName}RegistrationRecord"
        val validateTaskName = "validateSigning$variantName"
        val task = tasks.register<RegistrationRecordTask>(taskName) {
            keystore.set(signing.storeFile)
            storePassword.set(signing.storePassword)
            keyAlias.set(signing.keyAlias)
            packageName.set(variant.applicationId)
            // AGP creates the default debug keystore in
            // validateSigning<Variant>, so read it after that.
            dependsOn(tasks.matching { it.name == validateTaskName })
        }
        variant.sources.assets?.addGeneratedSourceDirectory(
            task,
            RegistrationRecordTask::outputDir,
        )
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
}

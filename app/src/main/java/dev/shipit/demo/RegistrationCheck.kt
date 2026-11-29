package dev.shipit.demo

import android.content.Context
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PackageInfoFlags
import android.content.pm.Signature
import android.os.Build
import org.json.JSONObject
import java.security.MessageDigest

data class RegisteredKey(val label: String, val sha256: String)

data class CheckResult(
    val packageName: String,
    val installedKeys: List<String>,
    val registeredPackage: String,
    val registeredKeys: List<RegisteredKey>,
    val installSource: String,
) {
    val packageMatches: Boolean
        get() = packageName == registeredPackage

    val matchingKey: RegisteredKey?
        get() = registeredKeys.firstOrNull { registered ->
            installedKeys.any { installed ->
                installed.equals(registered.sha256, ignoreCase = true)
            }
        }

    val registered: Boolean
        get() = packageMatches && matchingKey != null

    /**
     * The two values the Android Developer Console asks for, as one
     * block of text.
     */
    val registrationDetails: String
        get() {
            val signingKey = installedKeys.firstOrNull() ?: "unknown"
            return "Package name: $packageName\n" +
                "Signing key SHA-256: $signingKey"
        }
}

/**
 * SHA-256 of the DER-encoded signing certificate, formatted like
 * `keytool` and the consoles show it.
 */
fun Signature.sha256(): String = MessageDigest
    .getInstance("SHA-256")
    .digest(toByteArray())
    .joinToString(":") { "%02X".format(it) }

/**
 * Certificates the installed APK is signed with right now (current
 * signer, not rotation history).
 */
fun installedSigningKeys(context: Context): List<String> {
    val pm = context.packageManager
    val name = context.packageName
    val flag = PackageManager.GET_SIGNING_CERTIFICATES
    val info = if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageInfo(name, PackageInfoFlags.of(flag.toLong()))
    } else {
        @Suppress("DEPRECATION") pm.getPackageInfo(name, flag)
    }
    val signing = info.signingInfo ?: return emptyList()
    val signers = if (signing.hasMultipleSigners()) {
        signing.apkContentsSigners.toList()
    } else {
        val current = signing.signingCertificateHistory.lastOrNull()
        listOfNotNull(current)
    }
    return signers.map { it.sha256() }
}

/**
 * Reads the bundled record that stands in for what was registered in
 * the Developer Console.
 */
fun loadRegistration(
    context: Context,
): Pair<String, List<RegisteredKey>> {
    val text = context.assets
        .open("registration.json")
        .bufferedReader()
        .use { it.readText() }
    val json = JSONObject(text)
    val keys = json.getJSONArray("keys")
    val packageName = json.getString("packageName")
    val registeredKeys = List(keys.length()) { i ->
        val key = keys.getJSONObject(i)
        RegisteredKey(
            label = key.getString("label"),
            sha256 = key.getString("sha256"),
        )
    }
    return packageName to registeredKeys
}

/**
 * Raw installer facts from the platform, so the screen shows what
 * Android recorded, not a guess.
 */
fun installSource(context: Context): String {
    if (Build.VERSION.SDK_INT < 30) {
        return "Not available below Android 11"
    }
    val pm = context.packageManager
    val src = pm.getInstallSourceInfo(context.packageName)
    val noInstaller = src.installingPackageName == null
    val fromShell = src.initiatingPackageName == "com.android.shell"
    val viaShell = noInstaller || fromShell
    val origin = if (viaShell) {
        "ADB / shell"
    } else {
        "Installer app"
    }
    val kind = if (Build.VERSION.SDK_INT >= 33) {
        when (src.packageSource) {
            PackageInstaller.PACKAGE_SOURCE_STORE -> "store"
            PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE -> "local file"
            PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE ->
                "downloaded file"
            PackageInstaller.PACKAGE_SOURCE_OTHER -> "other"
            else -> "unspecified"
        }
    } else {
        "n/a"
    }
    return buildString {
        append(origin)
        append("\ninstaller: ${src.installingPackageName ?: "none"}")
        append("\ninitiator: ${src.initiatingPackageName ?: "none"}")
        append("\nsource: $kind")
    }
}

fun runCheck(context: Context): CheckResult {
    val (pkg, keys) = loadRegistration(context)
    return CheckResult(
        packageName = context.packageName,
        installedKeys = installedSigningKeys(context),
        registeredPackage = pkg,
        registeredKeys = keys,
        installSource = installSource(context),
    )
}

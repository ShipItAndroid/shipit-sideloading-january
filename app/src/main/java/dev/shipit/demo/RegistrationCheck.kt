package dev.shipit.demo

import android.content.Context
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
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
    val packageMatches: Boolean get() = packageName == registeredPackage
    val matchingKey: RegisteredKey?
        get() = registeredKeys.firstOrNull { reg -> installedKeys.any { it.equals(reg.sha256, ignoreCase = true) } }
    val registered: Boolean get() = packageMatches && matchingKey != null

    /** The two values the Android Developer Console asks for, as one block of text. */
    val registrationDetails: String
        get() = "Package name: $packageName\nSigning key SHA-256: ${installedKeys.firstOrNull() ?: "unknown"}"
}

/** SHA-256 of the DER-encoded signing certificate, formatted like `keytool` and the consoles show it. */
fun Signature.sha256(): String =
    MessageDigest.getInstance("SHA-256").digest(toByteArray()).joinToString(":") { "%02X".format(it) }

/** Certificates the installed APK is signed with right now (current signer, not rotation history). */
fun installedSigningKeys(context: Context): List<String> {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    }
    val signing = info.signingInfo ?: return emptyList()
    val signers = if (signing.hasMultipleSigners()) signing.apkContentsSigners.toList()
                  else listOfNotNull(signing.signingCertificateHistory.lastOrNull()) // last = current
    return signers.map { it.sha256() }
}

/** Reads the bundled record that stands in for what was registered in the Developer Console. */
fun loadRegistration(context: Context): Pair<String, List<RegisteredKey>> {
    val json = JSONObject(context.assets.open("registration.json").bufferedReader().use { it.readText() })
    val keys = json.getJSONArray("keys")
    return json.getString("packageName") to List(keys.length()) { i ->
        keys.getJSONObject(i).let { RegisteredKey(it.getString("label"), it.getString("sha256")) }
    }
}

/** Raw installer facts from the platform, so the screen shows what Android recorded, not a guess. */
fun installSource(context: Context): String {
    if (Build.VERSION.SDK_INT < 30) return "Not available below Android 11"
    val src = context.packageManager.getInstallSourceInfo(context.packageName)
    val kind = if (Build.VERSION.SDK_INT >= 33) when (src.packageSource) {
        PackageInstaller.PACKAGE_SOURCE_STORE -> "store"
        PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE -> "local file"
        PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE -> "downloaded file"
        PackageInstaller.PACKAGE_SOURCE_OTHER -> "other"
        else -> "unspecified"
    } else "n/a"
    val viaShell = src.installingPackageName == null || src.initiatingPackageName == "com.android.shell"
    return buildString {
        append(if (viaShell) "ADB / shell" else "Installer app")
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

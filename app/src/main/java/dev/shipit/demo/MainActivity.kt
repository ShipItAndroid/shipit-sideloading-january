package dev.shipit.demo

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Red = Color(0xFFFF6B6B)
private val Green = Color(0xFF5EE38C)
private val Muted = Color(0xFFB8BCC6)
private val CardBg = Color(0xFF1E2230)

private enum class Screen { CHECK, REGISTER, FACTS }

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF11131A), surface = Color(0xFF11131A))) {
                Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    App()
                }
            }
        }
    }
}

@Composable
private fun App() {
    val context = LocalContext.current
    var result by remember { mutableStateOf(runCheck(context)) }
    var screen by remember { mutableStateOf(Screen.CHECK) }
    BackHandler(enabled = screen != Screen.CHECK) { screen = Screen.CHECK }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Registration key check", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Flavor: ${Variant.LABEL}", fontSize = 20.sp, color = Muted)
        when (screen) {
            Screen.CHECK -> CheckScreen(
                result,
                onRerun = { result = runCheck(context) },
                onRegister = { screen = Screen.REGISTER },
                onFacts = { screen = Screen.FACTS },
            )
            Screen.REGISTER -> RegisterScreen(result) { screen = Screen.CHECK }
            Screen.FACTS -> FactsScreen { screen = Screen.CHECK }
        }
    }
}

@Composable
private fun CheckScreen(r: CheckResult, onRerun: () -> Unit, onRegister: () -> Unit, onFacts: () -> Unit) {
    val color = if (r.registered) Green else Red
    val headline = when {
        r.registered -> "KEY REGISTERED"
        !r.packageMatches -> "PACKAGE NOT REGISTERED"
        else -> "KEY NOT REGISTERED"
    }
    val detail = if (r.registered) {
        "Package name and signing key both match the registration record (\"${r.matchingKey?.label}\")."
    } else {
        "This build's signing key is not in the registration record. Per Google, unregistered apps " +
            "can only be installed or updated with the advanced flow enabled, or with ADB."
    }
    Column(
        Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).padding(20.dp).testTag("verdict"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(headline, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, color = color)
        Text(detail, fontSize = 20.sp, lineHeight = 28.sp)
    }
    Text(Variant.SCENARIO, fontSize = 18.sp, color = Muted, lineHeight = 26.sp)

    BigButton("Run check again", "btn-rerun", onRerun)
    BigButton("Show what to register", "btn-register", onRegister)
    BigButton("What Google says", "btn-facts", onFacts, outlined = true)

    Field("Package name (this install)", r.packageName)
    Field("Signing key SHA-256 (this install)", r.installedKeys.joinToString("\n").ifEmpty { "none" }, mono = true, color = color)
    r.registeredKeys.forEach { Field("Registered: ${it.label}", it.sha256, mono = true) }
    Field("Installed via", r.installSource, mono = true)
    Footer()
}

@Composable
private fun RegisterScreen(r: CheckResult, onBack: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Text("What to register", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Text(
        "Registration links a package name to signing keys. These are the exact values for the APK " +
            "installed on this device.",
        fontSize = 20.sp, lineHeight = 28.sp,
    )
    Field("Package name", r.packageName)
    Field("Signing key SHA-256", r.installedKeys.firstOrNull() ?: "unknown", mono = true)
    BigButton("Copy registration details", "btn-copy", {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Registration details", r.registrationDetails))
        copied = true
    })
    if (copied) Text("Copied to clipboard.", fontSize = 20.sp, color = Green, modifier = Modifier.testTag("copied"))
    BigButton("Back to check", "btn-back", onBack, outlined = true)
    Footer()
}

@Composable
private fun FactsScreen(onBack: () -> Unit) {
    Text("What Google says", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    listOf(
        "\"Package name registration: the process of creating a formal, verifiable link between your " +
            "app's unique package name and signing keys.\"" to "developer.android.com/developer-verification/guides",
        "\"The Android Developer Console lets you add and verify multiple signing keys for a single package.\"" to
            "developer.android.com/developer-verification/guides/faq",
        "\"Apps installed using ADB won't require verification.\"" to
            "developer.android.com/developer-verification/guides/faq",
        "Limited distribution: up to 20 devices, no ID verification." to
            "developer.android.com/developer-verification/guides",
    ).forEach { (fact, source) ->
        Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).padding(16.dp)) {
            Text(fact, fontSize = 20.sp, lineHeight = 28.sp)
            Text(source, fontSize = 15.sp, color = Muted)
        }
    }
    BigButton("Back to check", "btn-back", onBack, outlined = true)
    Footer()
}

@Composable
private fun BigButton(text: String, tag: String, onClick: () -> Unit, outlined: Boolean = false) {
    val mod = Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag(tag)
    if (outlined) OutlinedButton(onClick, mod) { Text(text, fontSize = 20.sp) }
    else Button(onClick, mod, colors = ButtonDefaults.buttonColors()) { Text(text, fontSize = 20.sp) }
}

@Composable
private fun Field(label: String, value: String, mono: Boolean = false, color: Color = Color.Unspecified) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 16.sp, color = Muted)
        Text(
            value,
            fontSize = if (mono) 17.sp else 20.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            color = color,
            lineHeight = if (mono) 24.sp else 28.sp,
        )
    }
}

@Composable
private fun Footer() {
    Text(
        "In-app check against a bundled demo registration record. This is not a system dialog and " +
            "it does not contact Google.",
        fontSize = 15.sp, color = Muted, lineHeight = 22.sp,
    )
}

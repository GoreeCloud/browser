package com.goreecloud.browser

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.ui.*

private enum class Stage {
    MENU, USE, SAVE, EMPTY, EXPIRED, BLOCKED, LOCKED, VERIFY_USE, VERIFY_SAVE, VERIFY_LIST,
    PICK, CONFIRM, LIST, DETAIL, SENT, SAVED, SITE, PASSWORD
}

/** Synthetic accounts only. Never receives a site request or calls a credential provider. */
class PasskeyProof : ComponentActivity() {
    private var stage by mutableStateOf(Stage.MENU)
    private var account by mutableStateOf("")
    private var night by mutableStateOf<Boolean?>(null)

    private fun go(next: Stage, name: String = "") {
        account = name
        stage = next
    }

    private fun hide() {
        when (stage) {
            Stage.LIST, Stage.DETAIL, Stage.VERIFY_LIST -> go(Stage.LOCKED)
            Stage.PICK, Stage.CONFIRM, Stage.VERIFY_USE, Stage.VERIFY_SAVE, Stage.USE, Stage.SAVE -> go(Stage.EXPIRED)
            else -> Unit
        }
    }

    override fun onPause() {
        hide()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) hide()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = night ?: isSystemInDarkTheme()
            CompositionLocalProvider(LocalLook provides if (dark) Dark else Light) {
                Box(Modifier.fillMaxSize().background(look.bg).systemBarsPadding()) {
                    key(stage) {
                        if (stage == Stage.MENU) {
                            Menu(dark)
                        } else {
                            BackHandler { go(Stage.MENU) }
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Say("Passkey simulation", weight = FontWeight.Bold)
                                Say("No credentials are used", color = look.soft)
                            }
                            if (stage == Stage.SITE || stage == Stage.PASSWORD) {
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 88.dp)) {
                                    Trail()
                                    if (stage == Stage.SITE) {
                                        Heading("GoreeCloud Identity", "You’re signed out. Choose how you’d like to continue.")
                                        Action("Continue with a passkey", Stage.USE)
                                        Quiet("Use a password", Stage.PASSWORD)
                                    } else {
                                        Heading("Password sign-in", "The website would show its form here. This simulation never asks for a password.")
                                    }
                                    Quiet("All scenarios", Stage.MENU)
                                }
                            } else {
                                val manager = stage in setOf(Stage.LOCKED, Stage.VERIFY_LIST, Stage.LIST, Stage.DETAIL)
                                val close = if (manager) Stage.MENU else Stage.SITE
                                Rise({ go(close) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Mark(30.dp)
                                        Say("GoreeCloud Browser", Modifier.weight(1f).padding(start = 10.dp), weight = FontWeight.SemiBold)
                                        Tap("x", "Close simulation") { go(close) }
                                    }
                                    Trail()
                                    Prompt()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Menu(dark: Boolean) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp)) {
            Mark(42.dp)
            Heading("Passkey simulation", "Made-up accounts only. Nothing is saved or sent.", site = false)
            listOf(
                "Use a passkey" to Stage.USE, "Save a passkey" to Stage.SAVE,
                "No saved passkey" to Stage.EMPTY, "Request ended" to Stage.EXPIRED,
                "Site mismatch" to Stage.BLOCKED, "Manage passkeys" to Stage.LOCKED,
            ).forEach { (label, next) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { go(next) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Say(label, Modifier.weight(1f), size = 17.sp, weight = FontWeight.SemiBold)
                    Glyph("next", look.link)
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(look.line))
            }
            Words(if (dark) "Light mode" else "Dark mode", Modifier.fillMaxWidth()) { night = !dark }
            Wide("Exit simulation", Modifier.fillMaxWidth()) { finish() }
        }
    }

    @Composable
    private fun Prompt() {
        when (stage) {
            Stage.USE -> {
                Heading("Use a passkey?", "Unlock Browser to see accounts saved for this site on this phone.")
                Action("Unlock to choose", Stage.VERIFY_USE)
            }
            Stage.SAVE -> {
                Heading("Save a passkey?", "Save a passkey for alex@example.test on this phone only. If you lose your phone, you’ll need another way to sign in.")
                Action("Save on this phone", Stage.VERIFY_SAVE)
            }
            Stage.LOCKED -> {
                Heading("Your passkeys", "Unlock Browser to see passkeys saved on this phone.", site = false)
                Action("Unlock passkeys", Stage.VERIFY_LIST)
                Quiet("Close", Stage.MENU)
                return
            }
            Stage.VERIFY_USE, Stage.VERIFY_SAVE, Stage.VERIFY_LIST -> {
                Heading("Verify on this phone", "Android would ask you to verify. This simulation skips the device prompt.", stage != Stage.VERIFY_LIST)
                val next = when (stage) {
                    Stage.VERIFY_USE -> Stage.PICK
                    Stage.VERIFY_SAVE -> Stage.SAVED
                    else -> Stage.LIST
                }
                Action("Simulate verification", next)
            }
            Stage.PICK, Stage.LIST -> {
                val list = stage == Stage.LIST
                Heading(if (list) "On this phone" else "Choose an account", "Only accounts for this site are shown.")
                for (name in listOf("Alex", "Sam")) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).clickable(role = Role.Button) {
                        go(if (list) Stage.DETAIL else Stage.CONFIRM, name)
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).background(look.field, CircleShape), Alignment.Center) {
                            Say(name.take(1), color = look.link)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Say(name, weight = FontWeight.Bold)
                            Say(name.lowercase() + "@example.test", color = look.soft, size = 14.sp)
                        }
                        Glyph("next", look.link)
                    }
                }
                if (list) {
                    Quiet("Lock passkeys", Stage.LOCKED)
                    return
                }
            }
            Stage.CONFIRM -> {
                Heading("Sign in as $account?", "${account.lowercase()}@example.test will be used for this request.")
                Action("Use passkey", Stage.SENT)
                Quiet("Choose another account", Stage.PICK)
            }
            Stage.DETAIL -> {
                Heading("$account’s passkey", "Saved on this phone for ${account.lowercase()}@example.test. You’ll need another sign-in method if you lose this phone.")
                Action("Back to passkeys", Stage.LIST)
                Quiet("Lock passkeys", Stage.LOCKED)
                return
            }
            Stage.SAVED, Stage.SENT -> {
                if (stage == Stage.SAVED) Heading("Passkey preview complete", "Registration needs the site’s confirmation. No key was created here.")
                else Heading("Back to Identity", "The site would now check the response. This simulation sent nothing.")
                Action("All scenarios", Stage.MENU)
                return
            }
            Stage.EMPTY, Stage.BLOCKED, Stage.EXPIRED -> {
                when (stage) {
                    Stage.EMPTY -> Heading("No passkey here", "This phone has no saved passkey for this site. Choose another way to sign in.")
                    Stage.BLOCKED -> Heading("Request blocked", "This page asked for a passkey for another site. Browser didn’t share any account information.")
                    else -> Heading("Request ended", "The page changed or the request timed out. Start again from the site when you’re ready.", site = false)
                }
                Action("Return to Identity", Stage.SITE)
                return
            }
            else -> return
        }
        Quiet("Cancel", if (stage == Stage.VERIFY_LIST) Stage.LOCKED else Stage.SITE)
    }

    @Composable
    private fun Heading(title: String, copy: String, site: Boolean = true) {
        Title(title, Modifier.padding(vertical = 10.dp), 28.sp)
        if (site) Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph("lock", look.fg, 19.dp)
            Say("identity.example.test", Modifier.padding(start = 7.dp), 17.sp, weight = FontWeight.Bold)
        }
        Say(copy, Modifier.padding(vertical = 16.dp), color = look.soft)
    }

    @Composable
    private fun Action(label: String, next: Stage) = Wide(label, Modifier.fillMaxWidth()) { go(next) }

    @Composable
    private fun Quiet(label: String, next: Stage) = Words(label, Modifier.fillMaxWidth()) { go(next) }
}

@Composable
private fun Trail() {
    val sky = look.pick
    val hill = if (look.dark) Color(0xFF436FA7) else Sky
    val paths = remember {
        listOf(
            "M12 89Q42 71 67 42T133 27Q190 54 211 36T273 45L309 89Z",
            "M9 89L64 48L97 73L138 42L176 69L235 42L310 89Z",
            "M6 88Q62 55 125 80T258 67L316 89Q163 119 6 88Z",
            "M52 93Q120 77 106 90T177 93Q219 91 214 78T276 74",
            "M20 86l12-24 12 24h-9v6h-6v-6Zm234-7 15-33 15 33h-12v12h-6V79Zm25 6 11-22 11 22h-9v6h-4v-6Z",
            "M155 42h47l8 8-9 10-7-5-6 6-7-6-5 4h-21a25 25 0 1 1 0-17Z",
        ).map { path(it) }
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(320f / 110f)) {
        val s = size.width / 320f
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawPath(paths[0], sky)
            drawCircle(Gold, 20f, Offset(225f, 31f))
            drawPath(paths[1], hill)
            drawPath(paths[2], Color(0xFF24518B))
            drawPath(paths[3], Color.White, style = Stroke(2.8f, cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 6f))))
            drawPath(paths[4], Navy)
            withTransform({ rotate(-29f, Offset(160f, 50f)) }) {
                drawPath(paths[5], Gold)
                drawPath(paths[5], Navy, style = Stroke(4f, join = StrokeJoin.Round))
                drawCircle(Navy, 9f, Offset(127f, 50f))
                drawCircle(sky, 5f, Offset(127f, 50f))
            }
        }
    }
}

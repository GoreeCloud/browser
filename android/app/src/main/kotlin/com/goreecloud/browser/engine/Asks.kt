package com.goreecloud.browser.engine

import android.net.Uri
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse

enum class Want(val question: String, val icon: String) {
    Location("Share where you are with %s?", "pin"),
    Camera("Let %s use your camera?", "camera"),
    Microphone("Let %s use your microphone?", "mic"),
    CameraAndMicrophone("Let %s use your camera and microphone?", "camera"),
    Protected("Let %s play protected video?", "lock"),
    HomeNetwork("Let %s reach devices on your home network?", "home"),
    Cookies("Let %s use its own cookies inside this page?", "lock"),
}
enum class Reply { Once, While, No }

/** Something that needs the person. Shown one at a time, and only for the tab on screen. */
sealed class Ask(val tab: Tab) {
    class Permission(tab: Tab, val want: Want, val site: String, val canBeRough: Boolean, val answer: (Reply, rough: Boolean) -> Unit) : Ask(tab)
    class Message(tab: Tab, val site: String, val text: String, val yes: String, val no: String?, val answer: (Boolean) -> Unit) : Ask(tab)
    class Words(tab: Tab, val site: String, val text: String, val start: String, val answer: (String?) -> Unit) : Ask(tab)
    class SignIn(tab: Tab, val site: String, val secure: Boolean, val answer: (String?, String) -> Unit) : Ask(tab)
    class Choose(tab: Tab, val choices: List<Choice>, val several: Boolean, val answer: (List<String>?) -> Unit) : Ask(tab)
    class Time(tab: Tab, val type: Int, val start: String, val answer: (String?) -> Unit) : Ask(tab)
    class Save(tab: Tab, val name: String, val size: Long, val site: String, val risky: Boolean, val answer: (Boolean) -> Unit) : Ask(tab)
    class Link(tab: Tab, val url: String, val text: String, val image: String?) : Ask(tab)

    /** Used when the tab goes away before an answer. It always means no. */
    fun refuse() = when (this) {
        is Permission -> answer(Reply.No, false)
        is Message -> answer(false)
        is Words -> answer(null)
        is SignIn -> answer(null, "")
        is Choose -> answer(null)
        is Time -> answer(null)
        is Save -> answer(false)
        is Link -> Unit
    }
}
class Choice(val id: String, val label: String, val chosen: Boolean, val off: Boolean, val heading: Boolean)

/** What only a screen can do. Null while no screen is open. */
interface Host {
    /** Takes a picture of the page on screen, for Tabs. */
    fun snap()
    fun permissions(names: List<String>, done: (Boolean) -> Unit)
    fun files(types: Array<String>, several: Boolean, done: (List<Uri>) -> Unit)
    fun fullscreen(on: Boolean)
}

/** Turns the engine's prompts into questions, and the answers back. */
class Prompts(private val browser: Browser, private val tab: Tab) : PromptDelegate {
    private val site get() = com.goreecloud.browser.core.Pages.site(tab.url)
    private fun ask(make: (GeckoResult<PromptResponse>) -> Ask): GeckoResult<PromptResponse> =
        GeckoResult<PromptResponse>().also { browser.ask(make(it)) }

    override fun onAlertPrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.AlertPrompt) =
        ask { r -> Ask.Message(tab, site, p.message.orEmpty(), "OK", null) { r.complete(p.dismiss()) } }

    override fun onButtonPrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.ButtonPrompt) =
        ask { r -> Ask.Message(tab, site, p.message.orEmpty(), "OK", "Cancel") { yes ->
            r.complete(p.confirm(if (yes) PromptDelegate.ButtonPrompt.Type.POSITIVE else PromptDelegate.ButtonPrompt.Type.NEGATIVE)) } }

    override fun onTextPrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.TextPrompt) =
        ask { r -> Ask.Words(tab, site, p.message.orEmpty(), p.defaultValue.orEmpty()) { r.complete(if (it == null) p.dismiss() else p.confirm(it)) } }

    override fun onBeforeUnloadPrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.BeforeUnloadPrompt) =
        ask { r -> Ask.Message(tab, site, "Leave this page? What you typed here may not be sent.", "Leave", "Stay") {
            r.complete(p.confirm(if (it) org.mozilla.geckoview.AllowOrDeny.ALLOW else org.mozilla.geckoview.AllowOrDeny.DENY)) } }

    override fun onRepostConfirmPrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.RepostConfirmPrompt) =
        ask { r -> Ask.Message(tab, site, "Send the form again? That could repeat an order or a message.", "Send again", "Cancel") {
            r.complete(p.confirm(if (it) org.mozilla.geckoview.AllowOrDeny.ALLOW else org.mozilla.geckoview.AllowOrDeny.DENY)) } }

    override fun onAuthPrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.AuthPrompt) =
        ask { r -> Ask.SignIn(tab, site, tab.secure) { name, word -> r.complete(if (name == null) p.dismiss() else p.confirm(name, word)) } }

    override fun onChoicePrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.ChoicePrompt) = ask { r ->
        val flat = ArrayList<Choice>()
        fun add(items: Array<out PromptDelegate.ChoicePrompt.Choice>) {
            for (c in items) if (!c.separator) {
                flat += Choice(c.id, c.label, c.selected, c.disabled, c.items != null)
                c.items?.let(::add)
            }
        }
        add(p.choices)
        val several = p.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE
        Ask.Choose(tab, flat, several) { ids ->
            r.complete(if (ids == null) p.dismiss() else if (several) p.confirm(ids.toTypedArray()) else ids.firstOrNull()?.let { p.confirm(it) } ?: p.dismiss())
        }
    }

    override fun onDateTimePrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.DateTimePrompt) =
        ask { r -> Ask.Time(tab, p.type, p.defaultValue.orEmpty()) { r.complete(if (it == null) p.dismiss() else p.confirm(it)) } }

    override fun onFilePrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.FilePrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        val host = browser.host ?: return GeckoResult.fromValue(p.dismiss())
        val several = p.type == PromptDelegate.FilePrompt.Type.MULTIPLE
        val types = p.mimeTypes.orEmpty().filter { '/' in it }.toTypedArray().ifEmpty { arrayOf("*/*") }
        host.files(types, several) { files ->
            result.complete(if (files.isEmpty()) p.dismiss() else if (several) p.confirm(browser.context, files.toTypedArray()) else p.confirm(browser.context, files.first()))
        }
        return result
    }

    override fun onSharePrompt(s: org.mozilla.geckoview.GeckoSession, p: PromptDelegate.SharePrompt): GeckoResult<PromptResponse> {
        browser.share(listOfNotNull(p.text, p.uri).joinToString("\n"))
        return GeckoResult.fromValue(p.confirm(PromptDelegate.SharePrompt.Result.SUCCESS))
    }
}

package com.goreecloud.browser

import com.goreecloud.browser.PasskeyStage as Stage

internal enum class PasskeyStage {
    MENU, USE, SAVE, EMPTY, EXPIRED, BLOCKED, LOCKED, VERIFY_USE, VERIFY_SAVE, VERIFY_LIST,
    PICK, CONFIRM, LIST, DETAIL, SENT, SAVED, SITE, PASSWORD
}

/** Each rendering step has its own identity, even after returning to the same prompt. */
internal class PasskeyFrame(val stage: Stage = Stage.MENU, val account: String = "") {
    fun interrupted(): PasskeyFrame = when (stage) {
        Stage.LIST, Stage.DETAIL, Stage.VERIFY_LIST -> PasskeyFrame(Stage.LOCKED)
        Stage.PICK, Stage.CONFIRM, Stage.VERIFY_USE, Stage.VERIFY_SAVE, Stage.USE, Stage.SAVE ->
            PasskeyFrame(Stage.EXPIRED)
        else -> this
    }

    fun advance(source: PasskeyFrame, active: Boolean, next: Stage, name: String = ""): PasskeyFrame {
        if (!active) return interrupted()
        if (source !== this) return this
        return PasskeyFrame(next, name)
    }
}

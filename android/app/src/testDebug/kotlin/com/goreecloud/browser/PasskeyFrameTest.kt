package com.goreecloud.browser

import com.goreecloud.browser.PasskeyStage as Stage
import org.junit.Assert.*
import org.junit.Test

class PasskeyFrameTest {
    private val prompts = mapOf(
        Stage.VERIFY_USE to Stage.PICK,
        Stage.VERIFY_SAVE to Stage.SAVED,
        Stage.VERIFY_LIST to Stage.LIST,
    )

    @Test fun interruptionRejectsTheOldActionEvenAfterReturningToTheSameStage() {
        for ((stage, next) in prompts) {
            val old = PasskeyFrame(stage)
            val stopped = old.interrupted()
            assertEquals(if (stage == Stage.VERIFY_LIST) Stage.LOCKED else Stage.EXPIRED, stopped.stage)
            assertSame(stopped, stopped.advance(old, true, next))
            val fresh = PasskeyFrame(stage)
            assertSame(fresh, fresh.advance(old, true, next))
            val accepted = fresh.advance(fresh, true, next)
            assertEquals(next, accepted.stage)
            assertSame(accepted, accepted.advance(fresh, true, next))
        }
    }

    @Test fun cancellationConsumesTheAction() {
        for ((stage, next) in prompts) {
            val old = PasskeyFrame(stage)
            val cancelled = old.advance(old, true, if (stage == Stage.VERIFY_LIST) Stage.LOCKED else Stage.SITE)
            assertSame(cancelled, cancelled.advance(old, true, next))
        }
    }

    @Test fun inactiveWindowCannotVerifyOrKeepAnAccount() {
        for ((stage, next) in prompts) {
            val prompt = PasskeyFrame(stage)
            assertEquals(prompt.interrupted().stage, prompt.advance(prompt, false, next).stage)
        }
        for (stage in listOf(Stage.CONFIRM, Stage.DETAIL)) {
            val selected = PasskeyFrame(stage, "Sam")
            val hidden = selected.advance(selected, false, Stage.SENT)
            assertEquals("", hidden.account)
            assertEquals(if (stage == Stage.DETAIL) Stage.LOCKED else Stage.EXPIRED, hidden.stage)
            assertSame(hidden, hidden.advance(selected, true, Stage.SENT))
        }
    }
}

package com.mwagent.system.control

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnconfirmedToggleReportTest {
    @Test
    fun `unconfirmed switch is a failed report and signals reply to stop`() {
        val report = PhoneReport(
            listOf(StepReport("tap [3]", ActionResult.UnconfirmedToggle("Tap dispatched; switch state did not change"))),
            screenChanged = false,
            observed = null,
            hint = null,
        )

        assertTrue(report.failed)
        assertTrue(report.hasUnconfirmedToggle)
        assertTrue(report.render().contains("failed: Tap dispatched"))
    }

    @Test
    fun `ordinary failure does not stop the reply`() {
        val report = PhoneReport(listOf(StepReport("tap [3]", ActionResult.Failed("No target"))), null, null, null)

        assertTrue(report.failed)
        assertFalse(report.hasUnconfirmedToggle)
    }

    @Test
    fun `confirmed switch change does not stop the reply`() {
        val report = PhoneReport(listOf(StepReport("tap [3]", ActionResult.Done("Switch changed"))), true, null, null)

        assertFalse(report.failed)
        assertFalse(report.hasUnconfirmedToggle)
    }
}

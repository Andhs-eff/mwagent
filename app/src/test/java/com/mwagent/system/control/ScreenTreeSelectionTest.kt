package com.mwagent.system.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTreeSelectionTest {
    private fun raw(
        label: String,
        rowId: Int? = null,
        bounds: ScreenBox = ScreenBox(0, 100, 100, 140),
        clickable: Boolean = false,
        editable: Boolean = false,
        scrollable: Boolean = false,
        checked: Boolean? = null,
        enabled: Boolean = true,
        occludedByIme: Boolean = false,
    ) = RawElement(
        role = "Item",
        label = label,
        bounds = bounds,
        clickable = clickable,
        editable = editable,
        scrollable = scrollable,
        checked = checked,
        focused = false,
        enabled = enabled,
        viewId = null,
        className = "android.widget.TextView",
        partial = false,
        scrollMoves = "",
        occludedByIme = occludedByIme,
        rowId = rowId,
    )

    @Test
    fun `under the cap every element remains in screen order`() {
        val candidates = listOf(raw("Static A"), raw("Tap", clickable = true), raw("Static B"))

        val (selected, hidden) = ScreenTree.selectVisible(candidates, limit = 3)

        assertSame(candidates, selected)
        assertEquals(0, hidden)
    }

    @Test
    fun `over the cap interactive elements get priority while context remains and order is preserved`() {
        val candidates = listOf(
            raw("Context 1"), raw("Tap 1", clickable = true), raw("Context 2"),
            raw("Input", editable = true), raw("List", scrollable = true),
            raw("Switch", checked = false), raw("Tap 2", clickable = true), raw("Context 3"),
        )

        val (selected, hidden) = ScreenTree.selectVisible(candidates, limit = 5)

        assertEquals(listOf("Tap 1", "Input", "List", "Switch", "Tap 2"), selected.map { it.label })
        assertEquals(3, hidden)
        assertTrue(candidates[6].isInteractive)
        assertFalse(candidates[0].isInteractive)
    }

    @Test
    fun `unused interactive slots are filled with static labels`() {
        val candidates = listOf(
            raw("Text 1"), raw("Text 2"), raw("Tap", clickable = true),
            raw("Text 3"), raw("Text 4"), raw("Text 5"),
        )

        val (selected, hidden) = ScreenTree.selectVisible(candidates, limit = 4)

        assertEquals(listOf("Text 1", "Text 2", "Tap", "Text 3"), selected.map { it.label })
        assertEquals(2, hidden)
    }

    @Test
    fun `disabled and keyboard-covered controls still count toward selection`() {
        val candidates = listOf(
            raw("Disabled", clickable = true, enabled = false),
            raw("Behind keyboard", editable = true, occludedByIme = true),
            raw("Plain 1"), raw("Plain 2"),
        )

        val (selected, hidden) = ScreenTree.selectVisible(candidates, limit = 2)

        assertEquals(listOf("Disabled", "Behind keyboard"), selected.map { it.label })
        assertEquals(2, hidden)
    }

    @Test
    fun `a lone unlabelled switch inherits an overlapping label from its row`() {
        val label = raw("Wi-Fi", rowId = 7)
        val switch = raw("", rowId = 7, checked = false, bounds = ScreenBox(80, 110, 100, 130))
        val otherRow = raw("Bluetooth", rowId = 8)

        val labelled = ScreenTree.inheritRowLabels(listOf(label, switch, otherRow))

        assertEquals(listOf("Wi-Fi", "Wi-Fi", "Bluetooth"), labelled.map { it.label })
        assertEquals(false, labelled[1].checked)
        assertEquals(7, labelled[1].rowId)
    }

    @Test
    fun `row labels do not leak across rows or non-overlapping bounds`() {
        val candidates = listOf(
            raw("Nearby", rowId = 2),
            raw("", rowId = 3, checked = true),
            raw("Far", rowId = 3, bounds = ScreenBox(0, 200, 100, 240)),
            raw("", checked = false),
        )

        assertEquals("", ScreenTree.inheritRowLabels(candidates)[1].label)
        assertEquals("", ScreenTree.inheritRowLabels(candidates)[3].label)
    }

    @Test
    fun `ambiguous rows and already-labelled switches keep their own labels`() {
        val candidates = listOf(
            raw("Airplane mode", rowId = 4),
            raw("", rowId = 4, checked = false),
            raw("", rowId = 4, checked = true),
            raw("Own label", rowId = 5, checked = true),
            raw("Other label", rowId = 5),
        )

        val labelled = ScreenTree.inheritRowLabels(candidates)

        assertEquals(listOf("Airplane mode", "", "", "Own label", "Other label"), labelled.map { it.label })
    }

    @Test
    fun `inherited text is capped like screen labels`() {
        val labelled = ScreenTree.inheritRowLabels(listOf(raw("x".repeat(150), rowId = 1), raw("", rowId = 1, checked = false)))

        assertEquals("x".repeat(120), labelled[1].label)
    }
}

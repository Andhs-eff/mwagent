package com.mwagent.system.control

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction

class ScreenSnapshot(
    val packageName: String?,
    val elements: List<ScreenElement>,
    val hidden: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val cutouts: List<ScreenBox>,
    val probe: ScreenProbe,
    internal val nodes: Map<Int, AccessibilityNodeInfo>,
    val filteredBy: ElementSelector? = null,
    val totalElements: Int = elements.size + hidden,
) {
    val isSparse: Boolean get() = elements.size < SPARSE_ELEMENTS

    fun describe(detailed: Boolean = false, find: ElementSelector? = null): String =
        ScreenText.describe(packageName, screenWidth, screenHeight, cutouts, elements, hidden, detailed, find ?: filteredBy, totalElements)
}

private const val SPARSE_ELEMENTS = 3

internal data class RawElement(
    val role: String,
    val label: String,
    val bounds: ScreenBox,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checked: Boolean?,
    val focused: Boolean,
    val enabled: Boolean,
    val viewId: String?,
    val className: String,
    val partial: Boolean,
    val scrollMoves: String,
    val occludedByIme: Boolean,
    val inheritedLabel: Boolean = false,
    val rowId: Int? = null,
    val node: AccessibilityNodeInfo? = null,
) {
    val isInteractive: Boolean get() = clickable || editable || scrollable || checked != null
}

object ScreenTree {
    internal const val MAX_ELEMENTS = 160
    private const val CONTEXT_RESERVE_SHARE = 5
    private const val MAX_LABEL_CHARS = 120
    private const val MAX_ROW_HEIGHT_SHARE = 4
    private const val MOVES_SEPARATOR = "/"
    private const val PROGRESS_CLASS = "ProgressBar"
    private const val FINGERPRINT_SEED = 1125899906842597L
    private const val FINGERPRINT_PRIME = 31L
    private val WHITESPACE = Regex("""\s+""")

    fun capture(
        root: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int,
        cutouts: List<ScreenBox> = emptyList(),
        imeBounds: ScreenBox? = null,
        find: ElementSelector? = null,
    ): ScreenSnapshot {
        val candidates = mutableListOf<RawElement>()
        val labels = mutableListOf<String>()
        var loading = false
        var fingerprint = FINGERPRINT_SEED
        val maxRowHeight = (screenHeight / MAX_ROW_HEIGHT_SHARE).coerceAtLeast(1)
        walk(root, Rect(0, 0, screenWidth, screenHeight), maxRowHeight) { node, full, clipped, rowId ->
            if (isProgress(node)) loading = true
            val label = labelOf(node)
            if (label.isNotEmpty()) labels += label
            fingerprint = mix(fingerprint, label.hashCode(), clipped.left, clipped.top, clipped.right, clipped.bottom, flagsOf(node))
            val interactive = node.isClickable || node.isLongClickable || node.isEditable || node.isScrollable || node.isCheckable
            if (label.isEmpty() && !interactive) return@walk
            val box = ScreenBox.of(clipped)
            val occluded = imeBounds != null &&
                box.centerX in imeBounds.left..imeBounds.right &&
                box.centerY in imeBounds.top..imeBounds.bottom
            candidates += RawElement(
                role = roleOf(node),
                label = label,
                bounds = box,
                clickable = node.isClickable || node.isLongClickable,
                editable = node.isEditable,
                scrollable = node.isScrollable,
                checked = if (node.isCheckable) node.isChecked else null,
                focused = node.isFocused,
                enabled = node.isEnabled,
                viewId = node.viewIdResourceName?.substringAfter(":id/"),
                className = node.className?.toString().orEmpty(),
                partial = clipped != full,
                scrollMoves = if (node.isScrollable) scrollMovesOf(node) else "",
                occludedByIme = occluded,
                rowId = rowId,
                node = node,
            )
        }
        val labelled = inheritRowLabels(candidates)
        val (selected, hidden) = if (find != null && !find.isBlank) {
            val matching = labelled.filter { raw -> ElementPicker.matches(find, raw.toScreenElement()) }
            selectVisible(matching, MAX_ELEMENTS)
        } else {
            selectVisible(labelled, MAX_ELEMENTS)
        }
        val nodes = mutableMapOf<Int, AccessibilityNodeInfo>()
        val elements = selected.mapIndexed { index, raw ->
            val number = index + 1
            raw.node?.let { nodes[number] = it }
            ScreenElement(
                number = number,
                role = raw.role,
                label = raw.label,
                bounds = raw.bounds,
                clickable = raw.clickable,
                editable = raw.editable,
                scrollable = raw.scrollable,
                checked = raw.checked,
                focused = raw.focused,
                viewId = raw.viewId,
                className = raw.className,
                partial = raw.partial,
                scrollMoves = raw.scrollMoves,
                enabled = raw.enabled,
                occludedByIme = raw.occludedByIme,
                inheritedLabel = raw.inheritedLabel,
            )
        }
        val packageName = root?.packageName?.toString()
        return ScreenSnapshot(packageName, elements, hidden, screenWidth, screenHeight, cutouts, ScreenProbe(packageName, fingerprint, labels, loading), nodes, find, labelled.size)
    }

    private fun RawElement.toScreenElement() = ScreenElement(
        number = 0, role = role, label = label, bounds = bounds, clickable = clickable,
        editable = editable, scrollable = scrollable, checked = checked, focused = focused,
        viewId = viewId, className = className, partial = partial, scrollMoves = scrollMoves,
        enabled = enabled, occludedByIme = occludedByIme, inheritedLabel = inheritedLabel,
    )

    internal fun inheritRowLabels(candidates: List<RawElement>): List<RawElement> {
        if (candidates.none { it.checked != null && it.label.isEmpty() && it.rowId != null }) return candidates
        val byRow = candidates.filter { it.rowId != null }.groupBy { it.rowId!! }
        return candidates.map { item ->
            if (item.checked == null || item.label.isNotEmpty() || item.rowId == null) return@map item
            val peers = byRow[item.rowId].orEmpty()
            if (peers.count { it.checked != null } != 1) return@map item
            val rowLabel = peers.firstOrNull {
                it !== item && it.checked == null && it.label.isNotEmpty() &&
                    it.bounds.top <= item.bounds.bottom && it.bounds.bottom >= item.bounds.top
            }?.label ?: return@map item
            item.copy(label = rowLabel.take(MAX_LABEL_CHARS), inheritedLabel = true)
        }
    }

    internal fun selectVisible(candidates: List<RawElement>, limit: Int = MAX_ELEMENTS): Pair<List<RawElement>, Int> {
        if (candidates.size <= limit) return candidates to 0
        val interactive = candidates.withIndex().filter { it.value.isInteractive }
        val static = candidates.withIndex().filterNot { it.value.isInteractive }
        val minContext = minOf(static.size, limit / CONTEXT_RESERVE_SHARE)
        val interactiveBudget = if (interactive.size <= limit) limit else (limit - minContext).coerceAtLeast(0)
        val keptInteractive = interactive.take(interactiveBudget)
        val staticBudget = limit - keptInteractive.size
        val chosen = (keptInteractive + static.take(staticBudget)).sortedBy { it.index }.map { it.value }
        return chosen to (candidates.size - chosen.size)
    }

    fun probe(root: AccessibilityNodeInfo?, screenWidth: Int, screenHeight: Int): ScreenProbe {
        val labels = mutableListOf<String>()
        var loading = false
        var fingerprint = FINGERPRINT_SEED
        walk(root, Rect(0, 0, screenWidth, screenHeight), maxRowHeight = 0) { node, _, clipped, _ ->
            if (isProgress(node)) loading = true
            val label = labelOf(node)
            if (label.isNotEmpty()) labels += label
            fingerprint = mix(fingerprint, label.hashCode(), clipped.left, clipped.top, clipped.right, clipped.bottom, flagsOf(node))
        }
        return ScreenProbe(root?.packageName?.toString(), fingerprint, labels, loading)
    }

    fun findAnywhere(root: AccessibilityNodeInfo?, text: String): List<AccessibilityNodeInfo> =
        root?.findAccessibilityNodeInfosByText(text).orEmpty()

    fun findByViewId(root: AccessibilityNodeInfo?, viewId: String): List<AccessibilityNodeInfo> {
        if (root == null || viewId.isBlank()) return emptyList()
        val shortId = viewId.substringAfter(":id/")
        val candidates = buildList {
            if (":id/" in viewId) add(viewId)
            else {
                root.packageName?.toString()?.takeIf { it.isNotEmpty() }?.let { add("$it:id/$shortId") }
                add("android:id/$shortId")
            }
        }.distinct()
        return candidates.flatMap { id -> root.findAccessibilityNodeInfosByViewId(id).orEmpty() }
    }

    private fun walk(
        root: AccessibilityNodeInfo?,
        screen: Rect,
        maxRowHeight: Int,
        visit: (AccessibilityNodeInfo, Rect, Rect, Int?) -> Unit,
    ) {
        var nextRowId = 1
        fun go(node: AccessibilityNodeInfo, inheritedRowId: Int?) {
            if (!node.isVisibleToUser) return
            val full = Rect().also(node::getBoundsInScreen)
            val clipped = Rect(full)
            if (!clipped.intersect(screen) || clipped.isEmpty) return
            val rowId = when {
                node.isScrollable -> null
                inheritedRowId != null -> inheritedRowId
                maxRowHeight > 0 && node.childCount > 1 && clipped.height() in 1..maxRowHeight -> nextRowId++
                else -> null
            }
            visit(node, full, clipped, rowId)
            for (index in 0 until node.childCount) node.getChild(index)?.let { go(it, rowId) }
        }
        root?.let { go(it, null) }
    }

    private fun isProgress(node: AccessibilityNodeInfo): Boolean = node.className?.toString()?.endsWith(PROGRESS_CLASS) == true

    private fun mix(seed: Long, vararg parts: Int): Long = parts.fold(seed) { acc, part -> acc * FINGERPRINT_PRIME + part }

    private fun flagsOf(node: AccessibilityNodeInfo): Int =
        (if (node.isChecked) 1 else 0) or (if (node.isFocused) 2 else 0) or (if (node.isSelected) 4 else 0) or (if (node.isEnabled) 8 else 0)

    private fun scrollMovesOf(node: AccessibilityNodeInfo): String {
        val ids = node.actionList.map { it.id }.toSet()
        val moves = listOfNotNull(
            "down".takeIf { AccessibilityAction.ACTION_SCROLL_DOWN.id in ids },
            "up".takeIf { AccessibilityAction.ACTION_SCROLL_UP.id in ids },
            "right".takeIf { AccessibilityAction.ACTION_SCROLL_RIGHT.id in ids },
            "left".takeIf { AccessibilityAction.ACTION_SCROLL_LEFT.id in ids },
        )
        if (moves.isNotEmpty()) return moves.joinToString(MOVES_SEPARATOR)
        return listOfNotNull(
            "down".takeIf { AccessibilityNodeInfo.ACTION_SCROLL_FORWARD in ids },
            "up".takeIf { AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD in ids },
        ).joinToString(MOVES_SEPARATOR)
    }

    private fun labelOf(node: AccessibilityNodeInfo): String {
        val parts = listOfNotNull(node.text, node.contentDescription, node.hintText.takeIf { node.text.isNullOrEmpty() })
            .map { it.toString().trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return parts.joinToString(ScreenElement.LABEL_SEPARATOR).replace(WHITESPACE, " ").take(MAX_LABEL_CHARS)
    }

    private fun roleOf(node: AccessibilityNodeInfo): String {
        val className = node.className?.toString()?.substringAfterLast('.').orEmpty()
        return when {
            node.isEditable -> "Input"
            node.isCheckable && className.contains("Switch", ignoreCase = true) -> "Switch"
            node.isCheckable -> "Checkbox"
            className.contains("Button", ignoreCase = true) -> "Button"
            className.contains("Image", ignoreCase = true) -> "Image"
            node.isScrollable -> "List"
            className.isEmpty() || className == "View" || className == "ViewGroup" -> if (node.isClickable) "Item" else "Text"
            className == "TextView" -> if (node.isClickable) "Item" else "Text"
            else -> className
        }
    }
}

package com.example.feature.floating

/**
 * Stable, durable default accent assignment for independent Note instances.
 *
 * Existing explicit/custom colors are retained. Legacy default colors are treated as
 * unassigned only until KEY_ACCENT_COLOR_ASSIGNED is persisted.
 */
internal object NoteAccentColorAllocator {
    val PALETTE = listOf(
        "#89B4FA",
        "#CBA6F7",
        "#A6E3A1",
        "#FAB387",
        "#F5C2E7",
        "#F9E2AF"
    )

    fun resolveColors(snapshots: List<MiniAppRecoverySnapshot>): Map<String, String> {
        val notes = snapshots
            .filter { it.appType == "note" || it.appType == "test_notes" }
            .sortedWith(compareBy<MiniAppRecoverySnapshot>({ it.timestamp }, { it.instanceId }))

        val resolved = linkedMapOf<String, String>()
        val used = mutableSetOf<String>()

        // Reserve colors that were already assigned or explicitly customized before
        // allocating colors to legacy instances that still carry the old shared default.
        for (snapshot in notes) {
            val existing = normalize(snapshot.payload[NotePersistenceCoordinator.KEY_ACCENT_COLOR])
                ?: continue
            val isAssigned = snapshot.payload[NotePersistenceCoordinator.KEY_ACCENT_COLOR_ASSIGNED] == "true"
            if (isAssigned || existing != NotePersistenceCoordinator.DEFAULT_ACCENT_COLOR) {
                resolved[snapshot.instanceId] = existing
                used.add(existing)
            }
        }

        var paletteCursor = 0
        for (snapshot in notes) {
            if (resolved.containsKey(snapshot.instanceId)) continue

            var selected: String? = null
            for (offset in PALETTE.indices) {
                val index = (paletteCursor + offset) % PALETTE.size
                val candidate = PALETTE[index]
                if (candidate !in used) {
                    selected = candidate
                    paletteCursor = (index + 1) % PALETTE.size
                    break
                }
            }

            if (selected == null) {
                selected = PALETTE[paletteCursor % PALETTE.size]
                paletteCursor = (paletteCursor + 1) % PALETTE.size
            }

            val chosen = selected ?: PALETTE[paletteCursor % PALETTE.size]
            resolved[snapshot.instanceId] = chosen
            used.add(chosen)
        }

        return resolved
    }

    private fun normalize(raw: String?): String? {
        val value = raw?.trim()?.removePrefix("#") ?: return null
        val valid = value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (!valid) return null
        return when (value.length) {
            6 -> "#${value.uppercase()}"
            8 -> "#${value.substring(2).uppercase()}"
            else -> null
        }
    }
}

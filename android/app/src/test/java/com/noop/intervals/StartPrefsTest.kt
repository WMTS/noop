package com.noop.intervals

import org.junit.Assert.assertEquals
import org.junit.Test

class StartPrefsTest {
    private val catalogue = listOf("Biking", "Hiking", "Running", "Walking", "Other")

    @Test fun mostUsedFirstTiesKeepCatalogueOrder() {
        val counts = mapOf("walking" to 3, "running" to 9, "other" to 3)
        assertEquals(
            listOf("Running", "Walking", "Other", "Biking", "Hiking"),
            StartPrefs.orderByUse(catalogue, { it }, counts),
        )
    }

    @Test fun noCountsKeepsCatalogueOrder() {
        assertEquals(catalogue, StartPrefs.orderByUse(catalogue, { it }, emptyMap()))
    }

    @Test fun seedFromRecentsRanksMostRecentHighest() {
        val seed = StartPrefs.seedFromRecents(listOf("Running", "Other", "Walking"))
        assertEquals(mapOf("running" to 3, "other" to 2, "walking" to 1), seed)
        assertEquals(
            listOf("Running", "Other", "Walking", "Biking", "Hiking"),
            StartPrefs.orderByUse(catalogue, { it }, seed),
        )
    }
}

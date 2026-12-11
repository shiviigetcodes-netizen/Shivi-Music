package com.opentune.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLayoutTest {
    /** A page left off the main list can only be reached by searching. */
    @Test fun everyPageIsOnTheMainList() {
        val listed = SETTINGS_HOME.flatMap { it.second }
        assertEquals(SETTINGS_CATEGORIES.map { it.key }.sorted(), listed.sorted())
    }

    @Test fun aboutKeepsAppAndDeveloperInformationWithoutUpdateOrCommunityLinks() {
        val entries = SETTINGS_CATEGORIES.first { it.key == "about" }.groups.flatMap { it.second }
        assertTrue(entries.containsAll(listOf("App information", "Developer information")))
        assertFalse(entries.any { it.contains("update", ignoreCase = true) || it.contains("what's new", ignoreCase = true) || it.contains("discord", ignoreCase = true) })
    }
}

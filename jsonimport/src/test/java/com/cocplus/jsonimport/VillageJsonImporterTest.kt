package com.cocplus.jsonimport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VillageJsonImporterTest {

    private val importer = VillageJsonImporter()

    @Test
    fun parsesTimersFromRealisticVillageJson() {
        val json = """
            {
              "tag": "#TEST123",
              "timestamp": 1795866809,
              "buildings": [
                {"data": 1000000, "lvl": 9, "timer": 146212},
                {"data": 1000001, "lvl": 12},
                {"data": 1000002, "lvl": 8, "timer": 0}
              ],
              "spells": [
                {"data": 26000009, "lvl": 3, "timer": 140589}
              ],
              "emotes": [240000000, 240000001]
            }
        """.trimIndent()

        val result = importer.parse(json)

        assertEquals("#TEST123", result.tag)
        assertEquals(1795866809L * 1000L, result.exportedAtMillis)
        assertEquals(2, result.items.size)
        assertEquals(1, result.skippedCount)
        val building = result.items.first { it.dataId == 1000000 }
        assertEquals(146212L, building.durationSeconds)
        assertEquals(1795866809L * 1000L + 146212L * 1000L, building.endAtMillis)
        assertTrue(result.items[0].endAtMillis < result.items[1].endAtMillis)
    }

    @Test
    fun emptyVillageProducesNoItems() {
        val result = importer.parse("""{"tag":"#EMPTY","timestamp":1795866809,"buildings":[]}""")
        assertTrue(result.items.isEmpty())
        assertEquals(0, result.skippedCount)
    }

    @Test
    fun builderApprenticeReducesEndTime() {
        val json = """
            {
              "tag": "#TEST",
              "timestamp": 1795866809,
              "helpers": [
                {"data": 124000000, "lvl": 1, "helper_cooldown": 2840}
              ],
              "buildings": [
                {"data": 1000031, "lvl": 2, "timer": 222186, "helper_recurrent": true}
              ]
            }
        """.trimIndent()
        val result = importer.parse(json)
        val item = result.items.first()
        val baseEnd = 1795866809L * 1000L + 222186L * 1000L
        assertTrue(item.helperAssigned)
        assertTrue("学徒应缩短结束时间", item.endAtMillis < baseEnd)
    }

    @Test
    fun parsesCraftedDefenseModuleTimers() {
        val json = """
            {
              "tag": "#TEST",
              "timestamp": 1795866809,
              "buildings": [
                {
                  "data": 1000097,
                  "types": [
                    {
                      "data": 152000011,
                      "modules": [
                        {"data": 151000033, "lvl": 2, "timer": 3600},
                        {"data": 151000034, "lvl": 1}
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = importer.parse(json)

        assertEquals(1, result.items.size)
        val item = result.items.first()
        assertEquals(151000033, item.dataId)
        assertEquals(3600L, item.durationSeconds)
        assertEquals("精制台·精工防御1·模组1 · Lv.2", item.displayName)
    }

    @Test
    fun groupSuggestionMatchesSection() {
        assertEquals("building", importer.suggestGroup("buildings"))
        assertEquals("building", importer.suggestGroup("heroes"))
        assertEquals("army", importer.suggestGroup("spells"))
        assertEquals("army", importer.suggestGroup("equipment"))
    }
}

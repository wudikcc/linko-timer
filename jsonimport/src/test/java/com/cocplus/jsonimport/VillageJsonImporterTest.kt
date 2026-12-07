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
        assertEquals("building", importer.suggestGroup("buildings2"))
        assertEquals("building", importer.suggestGroup("heroes"))
        assertEquals("building", importer.suggestGroup("heroes2"))
        assertEquals("building", importer.suggestGroup("traps"))
        assertEquals("building", importer.suggestGroup("traps2"))
        assertEquals("building", importer.suggestGroup("guardians"))
        assertEquals("army", importer.suggestGroup("spells"))
        assertEquals("army", importer.suggestGroup("equipment"))
        assertEquals("army", importer.suggestGroup("units"))
        assertEquals("army", importer.suggestGroup("units2"))
        assertEquals("army", importer.suggestGroup("siege_machines"))
        assertEquals("army", importer.suggestGroup("pets"))
    }

    /** 陷阱由建筑工人升级，弹簧、炸弹等不能被算进「军队升级」。 */
    @Test
    fun trapsBelongToBuildingGroup() {
        assertTrue(isTrapDataId(12000001)) // 隐形弹簧
        assertTrue(isTrapDataId(12000002)) // 巨型炸弹
        assertTrue(isTrapDataId(12000020)) // 终极炸弹
        assertTrue(!isTrapDataId(4000004)) // 炸弹人属于部队
        assertTrue(!isTrapDataId(1000000))
    }

    /**
     * 守卫（Smasher 107000001 / Longshot 107000000 / Logger 107000008）升级要占用建筑工人，
     * 属于「建筑和英雄」；战宠、装备、部队、法术都不占建筑工人。
     */
    @Test
    fun builderQueueDetectionMatchesGameData() {
        assertTrue(isBuilderUpgradeDataId(1000000)) // 建筑
        assertTrue(isBuilderUpgradeDataId(12000001)) // 陷阱
        assertTrue(isBuilderUpgradeDataId(28000000)) // 英雄
        assertTrue(isBuilderUpgradeDataId(107000001)) // 守卫
        assertTrue(!isBuilderUpgradeDataId(73000000)) // 战宠
        assertTrue(!isBuilderUpgradeDataId(106000000)) // 英雄装备
        assertTrue(!isBuilderUpgradeDataId(4000004)) // 部队
        assertTrue(!isBuilderUpgradeDataId(26000009)) // 法术
    }

    /** dataId 优先于分区名，避免不同导出工具的分区命名差异把陷阱 / 守卫判错。 */
    @Test
    fun dataIdOverridesSectionName() {
        assertEquals("building", importer.suggestGroup("units", 12000001)) // 陷阱被放进 units 分区
        assertEquals("building", importer.suggestGroup("pets", 107000001)) // 守卫被放进 pets 分区
        assertEquals("army", importer.suggestGroup("traps", 4000004)) // 部队被放进 traps 分区
        assertEquals("building", importer.suggestGroup("traps", 12000001))
    }

    @Test
    fun importedTrapSectionSuggestBuildingGroup() {
        val json = """
            {
              "tag": "#TEST",
              "timestamp": 1795866809,
              "traps": [
                {"data": 12000001, "lvl": 5, "timer": 7200},
                {"data": 12000002, "lvl": 4, "timer": 3600}
              ],
              "traps2": [
                {"data": 12000010, "lvl": 3, "timer": 1800}
              ],
              "guardians": [
                {"data": 107000001, "lvl": 6, "timer": 1036800}
              ],
              "pets": [
                {"data": 73000000, "lvl": 9, "timer": 500000}
              ]
            }
        """.trimIndent()

        val result = importer.parse(json)

        assertEquals(5, result.items.size)
        result.items.forEach { item ->
            val expected = if (item.section.startsWith("traps") || item.section == "guardians") {
                "building"
            } else {
                "army"
            }
            assertEquals(expected, importer.suggestGroup(item.section, item.dataId))
        }
    }
}

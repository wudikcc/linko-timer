package com.cocplus.jsonimport

import org.json.JSONArray
import org.json.JSONObject

object VillageSnapshotCodec {

    fun encode(snapshot: VillageSnapshot): String = JSONObject().apply {
        put("tag", snapshot.tag)
        put("exportedAtMillis", snapshot.exportedAtMillis)
        put("home", encodeWorld(snapshot.home))
        put("night", encodeWorld(snapshot.night))
    }.toString()

    fun decode(raw: String): VillageSnapshot? = runCatching {
        val json = JSONObject(raw)
        VillageSnapshot(
            tag = json.optString("tag"),
            exportedAtMillis = json.optLong("exportedAtMillis"),
            home = decodeWorld(json.optJSONArray("home")),
            night = decodeWorld(json.optJSONArray("night")),
        )
    }.getOrNull()

    private fun encodeWorld(world: VillageWorld): JSONArray = JSONArray().apply {
        world.groups.forEach { group ->
            put(JSONObject().apply {
                put("key", group.key)
                put("title", group.title)
                put("items", JSONArray().apply {
                    group.items.forEach { item ->
                        put(JSONObject().apply {
                            put("data", item.dataId)
                            put("lvl", item.level)
                            put("cnt", item.count)
                            put("cooldown", item.cooldownSeconds)
                        })
                    }
                })
            })
        }
    }

    private fun decodeWorld(array: JSONArray?): VillageWorld {
        if (array == null) return VillageWorld(emptyList())
        return VillageWorld(
            (0 until array.length()).mapNotNull { index ->
                runCatching {
                    val group = array.getJSONObject(index)
                    val items = group.optJSONArray("items") ?: JSONArray()
                    VillageGroup(
                        key = group.optString("key"),
                        title = group.optString("title"),
                        items = (0 until items.length()).mapNotNull { i ->
                            runCatching {
                                val item = items.getJSONObject(i)
                                VillageEntity(
                                    dataId = item.optInt("data"),
                                    level = item.optInt("lvl"),
                                    count = item.optInt("cnt", 1),
                                    cooldownSeconds = item.optLong("cooldown", 0),
                                )
                            }.getOrNull()
                        },
                    )
                }.getOrNull()
            },
        )
    }
}

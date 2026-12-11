#!/usr/bin/env python3
"""生成 app/src/main/assets/upgrade_catalog.json。

数据来自 ClashKingAssets 的 static_data（Supercell 客户端静态数据的社区整理版），
按游戏导出 JSON 的 dataId 归一化后写入离线升级目录。

用法：
    python tools/build_upgrade_catalog.py            # 使用 tools/data 缓存，缺失时下载
    python tools/build_upgrade_catalog.py --refresh  # 强制重新下载

dataId 映射：
    建筑 / 陷阱 / 兵种 / 法术 / 英雄 / 战宠 / 守护者：直接使用静态数据 _id
    装备：106000000 + (_id - 90000000)
    助手：124000000 + (_id - 93000000)
"""

from __future__ import annotations

import argparse
import json
import os
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA_DIR = os.path.join(ROOT, "tools", "data")
OUT_PATH = os.path.join(ROOT, "app", "src", "main", "assets", "upgrade_catalog.json")

RAW_BASE = "https://raw.githubusercontent.com/ClashKingInc/ClashKingAssets/main/assets/static_data"
SOURCE_COMMIT = "6da8ce864afe2b4510d3342e1c7374e48d7f5a49"
SOURCE_DATE = "2026-11-17"
SOURCE_VERSION = "TH19（2026-11）"

FILES = {
    "buildings": "buildings.json",
    "traps": "traps.json",
    "troops": "troops.json",
    "spells": "spells.json",
    "heroes": "heroes.json",
    "pets": "pets.json",
    "equipment": "equipment.json",
    "helpers": "helpers.json",
    "guardians": "guardians.json",
}

RESOURCE_MAP = {
    "Gold": "gold",
    "Elixir": "elixir",
    "Dark Elixir": "dark",
    "Builder Gold": "builderGold",
    "Builder Elixir": "builderElixir",
    "Gems": "gems",
    "Shiny Ore": "shinyOre",
    "Glowy Ore": "glowyOre",
    "Starry Ore": "starryOre",
}

ORE_MAP = {
    "shiny_ore": "shinyOre",
    "glowy_ore": "glowyOre",
    "starry_ore": "starryOre",
}

BUILDING_IDS = {
    "Laboratory": 1000007,
    "Spell Factory": 1000020,
    "Dark Spell Factory": 1000029,
    "Pet House": 1000068,
    "Blacksmith": 1000070,
    "Hero Hall": 1000071,
}

# 尚未开放升级、但会出现在导出 JSON 中的条目。
UNAVAILABLE = [
    (
        106000062,
        "护盾胸针尚未在正式版本开放升级，升级数据待官方上线后补充。",
    ),
    (
        106000063,
        "暴雪战斧将于 12 月打造活动中上线，官方尚未公布逐级升级费用。",
    ),
    (
        124000003,
        "勘探者尚未开放升级。",
    ),
]


def download(name: str, refresh: bool) -> dict:
    os.makedirs(DATA_DIR, exist_ok=True)
    path = os.path.join(DATA_DIR, f"ck_{name}.json")
    if refresh or not os.path.exists(path):
        url = f"{RAW_BASE}/{FILES[name]}"
        print(f"download {url}")
        with urllib.request.urlopen(url, timeout=120) as resp:
            content = resp.read()
        with open(path, "wb") as fh:
            fh.write(content)
    with open(path, encoding="utf-8") as fh:
        return json.load(fh)


def data_id(category: str, item_id: int) -> int:
    if category == "equipment":
        return 106000000 + (item_id - 90000000)
    if category == "helpers":
        return 124000000 + (item_id - 93000000)
    return item_id


def as_int(value) -> int:
    try:
        return int(value or 0)
    except (TypeError, ValueError):
        return 0


def level_cost(category: str, item: dict, level: dict) -> tuple[list[dict], str]:
    if category == "equipment":
        costs = []
        for key, mapped in ORE_MAP.items():
            amount = as_int((level.get("upgrade_cost") or {}).get(key))
            if amount > 0:
                costs.append({"resource": mapped, "amount": amount})
        return costs, ""

    amount = as_int(level.get("upgrade_cost") if "upgrade_cost" in level else level.get("build_cost"))
    if amount <= 0:
        return [], ""
    resource = RESOURCE_MAP.get(item.get("upgrade_resource") or "", "")
    if not resource:
        return [], ""
    alt = RESOURCE_MAP.get(level.get("alt_upgrade_resource") or "", "")
    return [{"resource": resource, "amount": amount}], alt


def level_duration(category: str, level: dict) -> int:
    if category in ("buildings", "traps"):
        return as_int(level.get("build_time"))
    return as_int(level.get("upgrade_time"))


def required_buildings(category: str, level: dict) -> list[dict]:
    if category == "troops":
        building, field = "Laboratory", "required_lab_level"
    elif category == "spells":
        # 法术和兵种一样在实验室研究：静态数据里的 production_building 只是
        # 产出建筑（法术工厂 / 暗黑法术工厂），升级门槛是 required_lab_level（实验室等级）。
        building, field = "Laboratory", "required_lab_level"
    elif category == "heroes":
        building, field = "Hero Hall", "required_hero_tavern_level"
    elif category == "pets":
        building, field = "Pet House", "required_pet_house_level"
    elif category == "equipment":
        building, field = "Blacksmith", "required_blacksmith_level"
    else:
        return []
    building_id = BUILDING_IDS.get(building)
    building_level = as_int(level.get(field))
    if not building_id or building_level <= 0:
        return []
    return [{"dataId": building_id, "level": building_level}]


def build_entries(category: str, items: list[dict]) -> list[dict]:
    """把静态数据转成目录条目。

    静态数据里两类字段的语义不同：
    - 建筑/陷阱：第 L 级记录的费用、时间、大本营要求都是「升到 L 级」的条件。
    - 兵种/法术/英雄/战宠/装备/助手/守护者：第 L 级记录的费用、时间是
      「L 级 → L+1 级」的条件，而大本营/实验室等要求属于「升到 L 级」。
      因此这类条目要从目标等级取门槛，从当前等级取费用与时间。
    """
    destination_categories = {"buildings", "traps", "helpers"}
    entries = []
    for item in items:
        levels = sorted(item.get("levels") or [], key=lambda lv: as_int(lv.get("level")))
        if not levels:
            continue
        did = data_id(category, as_int(item["_id"]))
        village = item.get("village") or "home"
        hall_id = 1000034 if village == "builderBase" else 1000001
        by_number = {as_int(lv.get("level")): lv for lv in levels}
        top_level = max(by_number)

        staged = []
        for number in sorted(by_number):
            if number < 1:
                continue
            level = by_number[number]
            costs, alt = level_cost(category, item, level)
            duration = level_duration(category, level)

            if category in destination_categories:
                if number == 1:
                    # 建筑/陷阱的第 1 级是「建造」；助手的第 1 级是解锁，不存在升级条目。
                    if category not in ("buildings", "traps"):
                        continue
                    from_level = 0
                    target = level
                else:
                    if not costs and duration <= 0:
                        continue
                    from_level = number - 1
                    target = level
            else:
                if number >= top_level:
                    continue
                target = by_number.get(number + 1)
                if target is None:
                    continue
                if not costs and duration <= 0:
                    continue
                from_level = number
                # 少数条目的当前级时间缺失（如野蛮人 1 级），退回目标级时间。
                if duration <= 0 and costs:
                    duration = level_duration(category, target)

            staged.append((from_level, target, costs, alt, duration))

        if not staged:
            continue

        if category in destination_categories:
            max_level = max(as_int(target.get("level")) for _, target, *_ in staged)
        else:
            max_level = min(top_level, max(as_int(target.get("level")) for _, target, *_ in staged))

        for from_level, target, costs, alt, duration in staged:
            entry = {
                "dataId": did,
                "fromLevel": from_level,
                "costs": costs,
                "durationSeconds": duration,
                "requiredHallId": hall_id,
                "requiredHallLevel": as_int(target.get("required_townhall")),
                "requiredBuildings": required_buildings(category, target),
                "maxLevel": max_level,
                "source": "clashking_static",
                "sourceKey": item.get("name") or "",
            }
            if alt:
                entry["altResource"] = alt
            entries.append(entry)
    return entries


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--refresh", action="store_true", help="强制重新下载静态数据")
    args = parser.parse_args()

    entries: list[dict] = []
    for category in FILES:
        payload = download(category, args.refresh)
        items = payload.get("items") or []
        category_entries = build_entries(category, items)
        print(f"{category:<10} items={len(items):>3} rules={len(category_entries):>4}")
        entries.extend(category_entries)

    entries.sort(key=lambda e: (e["dataId"], e["fromLevel"]))

    catalog = {
        "version": f"clashking-static-{SOURCE_DATE}",
        "generatedAt": "2026-12-06",
        "sources": [
            {
                "id": "clashking_static",
                "name": "ClashKingAssets static_data（Supercell 客户端静态数据整理）",
                "url": "https://github.com/ClashKingInc/ClashKingAssets/tree/main/assets/static_data",
                "rawBase": RAW_BASE,
                "fingerprint": SOURCE_COMMIT,
                "dataDate": SOURCE_DATE,
                "gameVersion": SOURCE_VERSION,
                "files": list(FILES.values()),
                "note": "建筑、陷阱、兵种、法术、英雄、战宠、装备、助手、守护者的逐级费用/时间/大本营及功能建筑门槛。",
            }
        ],
        "notes": [
            f"离线升级目录基于 Supercell 客户端静态数据整理，对应 {SOURCE_VERSION}。",
            "未计入黄金令牌、药水与活动加成。",
        ],
        "unavailable": [
            {"dataId": did, "reason": reason} for did, reason in UNAVAILABLE
        ],
        "entries": entries,
    }

    with open(OUT_PATH, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(catalog, fh, ensure_ascii=False, separators=(",", ":"))
        fh.write("\n")

    size = os.path.getsize(OUT_PATH)
    ids = {e["dataId"] for e in entries}
    print(f"entries={len(entries)} dataIds={len(ids)} size={size / 1024:.0f}KB -> {OUT_PATH}")


if __name__ == "__main__":
    main()

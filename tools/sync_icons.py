#!/usr/bin/env python3
"""补齐 jsonimport 的图标资源与 CocIcons 映射。

图标统一为 96px 高、透明裁边的 WebP，文件名 `{dataId}_{level}.webp`，
与 jsonimport/src/main/assets/icons 下既有资源一致。

素材来源（ClashKingAssets，社区整理的 Supercell 客户端资源）：
    assets/buildings/{home-village|builder-base}/{slug}/level_N.webp
    assets/traps/{home-village|builder-base}/{slug}/level_N.webp
    assets/troops/{slug}/icon.webp
    assets/heroes/{slug}/icon.webp
    assets/pets/{slug}/icon.webp
    assets/guardians/{slug}/icon.webp
    assets/spells/{slug}.webp

用法：
    python tools/sync_icons.py            # 只补缺失的图标
    python tools/sync_icons.py --refresh  # 重新下载文件树/素材缓存
"""

from __future__ import annotations

import argparse
import io
import json
import os
import re
import urllib.parse
import urllib.request

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA_DIR = os.path.join(ROOT, "tools", "data")
ICON_DIR = os.path.join(ROOT, "jsonimport", "src", "main", "assets", "icons")
KOTLIN_PATH = os.path.join(ROOT, "jsonimport", "src", "main", "java", "com", "cocplus", "jsonimport", "CocIcons.kt")
CATALOG_PATH = os.path.join(ROOT, "app", "src", "main", "assets", "upgrade_catalog.json")

RAW_BASE = "https://raw.githubusercontent.com/ClashKingInc/ClashKingAssets/main/"
TREE_URL = "https://api.github.com/repos/ClashKingInc/ClashKingAssets/git/trees/main?recursive=1"

CATEGORY_DIRS = {
    "buildings": "buildings",
    "traps": "traps",
    "troops": "troops",
    "heroes": "heroes",
    "pets": "pets",
    "guardians": "guardians",
    "spells": "spells",
    "obstacles": "obstacles",
    "decorations": "decorations",
}

VILLAGE_DIR = {"home": "home-village", "builderBase": "builder-base"}


def slug(text: str) -> str:
    # 部分静态数据用 \\q 包裹带引号的名称（如 "\\qFriendly\\q Flower"）
    return re.sub(r"[^a-z0-9]", "", text.lower().replace("\\q", ""))


def download(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "cocplus-icon-sync"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        return resp.read()


def load_tree(refresh: bool) -> list[str]:
    cache = os.path.join(DATA_DIR, "ck_tree_all.json")
    if refresh or not os.path.exists(cache):
        payload = json.loads(download(TREE_URL))
        with open(cache, "w", encoding="utf-8") as fp:
            json.dump(payload, fp)
    payload = json.load(open(cache, encoding="utf-8"))
    return [node["path"] for node in payload["tree"] if node["type"] == "blob"]


def load_static(name: str) -> list[dict]:
    path = os.path.join(DATA_DIR, f"ck_{name}.json")
    if not os.path.exists(path):
        payload = download(f"https://raw.githubusercontent.com/ClashKingInc/ClashKingAssets/main/assets/static_data/{name}.json")
        with open(path, "wb") as fp:
            fp.write(payload)
    return json.load(open(path, encoding="utf-8"))["items"]


def normalize_image(raw: bytes) -> bytes:
    image = Image.open(io.BytesIO(raw)).convert("RGBA")
    bbox = image.getbbox()
    if bbox:
        image = image.crop(bbox)
    width, height = image.size
    if height > 96:
        image = image.resize((max(1, round(width * 96 / height)), 96), Image.LANCZOS)
    buffer = io.BytesIO()
    image.save(buffer, format="WEBP", quality=90, method=6)
    return buffer.getvalue()


def read_existing_levels(kotlin: str) -> dict[int, list[int]]:
    block = kotlin.split("levelsById: Map<Int, IntArray> = mapOf(", 1)[1].split("\n    )", 1)[0]
    levels: dict[int, list[int]] = {}
    for match in re.finditer(r"(\d+) to intArrayOf\(([^)]*)\)", block):
        levels[int(match.group(1))] = [int(value) for value in match.group(2).split(",")]
    return levels


def write_levels(kotlin: str, levels: dict[int, list[int]]) -> str:
    head, rest = kotlin.split("levelsById: Map<Int, IntArray> = mapOf(", 1)
    tail = rest.split("\n    )", 1)[1]
    lines = [f"        {data_id} to intArrayOf({', '.join(str(level) for level in sorted(values))}),"
             for data_id, values in sorted(levels.items())]
    return head + "levelsById: Map<Int, IntArray> = mapOf(\n" + "\n".join(lines) + "\n    )" + tail


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--refresh", action="store_true", help="强制刷新素材文件树")
    args = parser.parse_args()

    os.makedirs(ICON_DIR, exist_ok=True)
    tree = load_tree(args.refresh)
    kotlin = open(KOTLIN_PATH, encoding="utf-8").read()
    levels = read_existing_levels(kotlin)

    catalog = json.load(open(CATALOG_PATH, encoding="utf-8"))["entries"]
    by_id: dict[int, int] = {}
    for entry in catalog:
        by_id[entry["dataId"]] = max(by_id.get(entry["dataId"], 0), entry["maxLevel"])

    # 索引素材：目录名 -> 该目录下所有图片；文件名（不含扩展名）-> 图片
    dir_files: dict[str, list[str]] = {}
    flat_files: dict[tuple[str, str], list[str]] = {}
    for path in tree:
        if not path.startswith("assets/") or not path.endswith(".webp"):
            continue
        parts = path.split("/")
        dir_files.setdefault(slug(parts[-2]), []).append(path)
        if len(parts) == 4:
            flat_files.setdefault((parts[1], slug(parts[-1].rsplit(".", 1)[0])), []).append(path)

    static = {name: load_static(name) for name in CATEGORY_DIRS}
    added: list[str] = []
    missing: list[str] = []

    for category, items in static.items():
        for item in items:
            data_id = int(item["_id"])
            if category == "equipment":
                data_id = 106000000 + (data_id - 90000000)
            if data_id in levels and category not in ("buildings", "traps"):
                continue
            key = slug(item.get("name") or "")
            village = VILLAGE_DIR.get(item.get("village") or "home", "home-village")

            if category in ("buildings", "traps"):
                cap = by_id.get(data_id, 0)
                paths = [
                    p for p in dir_files.get(key, [])
                    if re.search(r"level_\d+\.webp$", p) and f"/{village}/" in p
                    and (cap <= 0 or int(re.search(r"level_(\d+)", p).group(1)) <= cap)
                ]
                paths.sort(key=lambda p: int(re.search(r"level_(\d+)", p).group(1)))
                if not paths:
                    missing.append(f"{category}:{data_id}:{item.get('name')}")
                    continue
                written = []
                for path in paths:
                    match = re.search(r"level_(\d+)\.webp$", path)
                    if not match:
                        continue
                    level = int(match.group(1))
                    target = os.path.join(ICON_DIR, f"{data_id}_{level}.webp")
                    if not os.path.exists(target):
                        with open(target, "wb") as fp:
                            fp.write(normalize_image(download(RAW_BASE + urllib.parse.quote(path))))
                        added.append(os.path.basename(target))
                    written.append(level)
                if written:
                    levels[data_id] = sorted(set(written) | set(levels.get(data_id, [])))
                else:
                    missing.append(f"{category}:{data_id}:{item.get('name')}")
                continue

            if category in ("spells", "obstacles", "decorations"):
                path = next(
                    (p for p in flat_files.get((CATEGORY_DIRS[category], key), []) if f"/{village}/" in p),
                    None,
                )
            else:
                paths = dir_files.get(key, [])
                path = next((p for p in paths if p.endswith("/icon.webp")), None)
            if not path:
                missing.append(f"{category}:{data_id}:{item.get('name')}")
                continue
            level = by_id.get(data_id, 1) or 1
            target = os.path.join(ICON_DIR, f"{data_id}_{level}.webp")
            if not os.path.exists(target):
                with open(target, "wb") as fp:
                    fp.write(normalize_image(download(RAW_BASE + urllib.parse.quote(path))))
                added.append(os.path.basename(target))
            levels[data_id] = [level]

    if added:
        open(KOTLIN_PATH, "w", encoding="utf-8").write(write_levels(kotlin, levels))
    print(f"新增图标 {len(added)} 个，映射 ID 共 {len(levels)} 个")
    if missing:
        print("未找到素材：")
        for line in missing:
            print("  ", line)


if __name__ == "__main__":
    main()

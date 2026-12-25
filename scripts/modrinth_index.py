#!/usr/bin/env python3
"""Makes the index of the buildings in the open packs of Modrinth.

The script searches the mods and the data packs of Modrinth that change the generation of the world and that have a
license of LICENSES. It reads the structures (.nbt) of the newest file of each pack, and keeps the buildings:

- The name of the file or of its folder tells the type of the building (see TAGS).
- The structure is complete: it is not a part of a building, and it has no connection to other parts.
- The structure contains only blocks of Minecraft, and it is not in the namespace of Minecraft. A pack uses this
  namespace to replace the buildings of Minecraft, thus these files can be changed copies of them.
- The structure is not a copy of a structure in a pack with more downloads.

The index gives the position of each structure in the file of the pack. The mod gets only these bytes from Modrinth.

Usage:
    scripts/modrinth_index.py [--cache FOLDER] [--output FILE]
"""
import argparse
import gzip
import hashlib
import json
import re
import struct
import sys
import time
import urllib.parse
import urllib.request
import zipfile
import zlib
from concurrent.futures import ProcessPoolExecutor
from functools import partial
from pathlib import Path

API = "https://api.modrinth.com/v2"
USER_AGENT = "SchematicBrowser-index (+https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser)"
OUTPUT = Path(__file__).parent.parent / "src/main/resources/assets/schematicbrowser/modrinth.json"

LICENSES = (
    "CC0-1.0", "Unlicense", "MIT", "Apache-2.0", "BSD-2-Clause", "BSD-3-Clause", "ISC", "Zlib", "CC-BY-4.0",
    "CC-BY-SA-4.0", "MPL-2.0", "LGPL-2.1-only", "LGPL-2.1-or-later", "LGPL-3.0-only", "LGPL-3.0-or-later",
    "GPL-2.0-only", "GPL-2.0-or-later", "GPL-3.0-only", "GPL-3.0-or-later", "AGPL-3.0-only", "AGPL-3.0-or-later")
WORDS = ("village", "house", "houses", "structures", "medieval", "castle", "building", "town", "tower", "cottage",
         "tavern")

# The data version of Minecraft 26.1.2. The game cannot read a structure of a newer version.
MAX_DATA_VERSION = 4790
PROCESSES = 4
MAX_PACK_BYTES = 40_000_000
MAX_STRUCTURE_BYTES = 4_000_000
MIN_BLOCKS = 80
MIN_BLOCK_TYPES = 6
MIN_HEIGHT = 5
MIN_WIDTH = 5
MAX_SIDE = 128
# One connection joins a building to its street.
MAX_CONNECTIONS = 1

AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:structure_void", "minecraft:jigsaw",
       "minecraft:structure_block", "minecraft:barrier"}

# The words of each tag. The ids are the ids of MineMev, when MineMev has the tag.
TAGS = {
    "houses": "house home cottage cabin hut villa mansion manor chalet bungalow homestead residence",
    "towers": "tower lighthouse watchtower belfry",
    "castles": "castle fort fortress keep citadel palace stronghold",
    "churches": "church chapel temple shrine cathedral monastery pagoda sanctuary",
    "farms": "farm barn stable mill windmill watermill greenhouse granary",
    "shops": "shop store market tavern inn bakery library smith blacksmith smithy forge weaponsmith toolsmith armorer "
             "armourer butcher fletcher mason tannery cartographer workshop pub restaurant",
    "bridges": "bridge",
    "ships": "ship boat airship galleon",
}
WORD_TAGS = {word: tag for tag, words in TAGS.items() for word in words.split()}

# A structure with one of these words is a part of a building, a decoration, or a copy for the zombies.
PARTS = set("""
    part piece side top bottom upper lower middle mid center centre corner floor room roof wall walls interior
    inside outside base basement cellar foundation entrance door hall hallway corridor stairs staircase stair segment
    section left right front back end start street streets road path paths terminator zombie zombies mob mobs villager
    villagers npc npcs decor decoration decorations feature features tree trees plant plants lamp chest loot
    well pen pens cage grave graveyard hole fountain fence meeting trap spawner spawners addon addons half connector ladder attic chimney balcony underground dungeon
    """.split())
GENERIC = set("house home building structure structures village villages houses common small medium large big sm md lg "
              "tower farm shop variant".split())


def words_of(text):
    """Splits a name of a file or of a folder in lowercase words, with no number."""
    text = re.sub(r"([a-z])([A-Z])", r"\1 \2", text)
    return [w for w in re.split(r"[^a-z]+", text.lower()) if w]


def tag_of(words):
    """Gives the tag of the last word that tells a type of building, or None."""
    for word in reversed(words):
        for form in (word, word.removesuffix("s"), word.removesuffix("es")):
            if form in WORD_TAGS:
                return WORD_TAGS[form]
    return None


def split_path(path):
    """Gives the folders below "structure" and the name of the file, with no extension."""
    parts = path.removesuffix(".nbt").split("/")
    return parts[3:-1], parts[-1]


def name_of(path):
    """Makes the name for the player. A name with only general words gets the name of the folder."""
    folders, file_name = split_path(path)
    text = re.sub(r"([a-z])([A-Z])", r"\1 \2", file_name)
    text = " ".join(re.split(r"[^A-Za-z0-9]+", text)).strip().lower()
    if not set(words_of(file_name)) - GENERIC:
        for folder in reversed(folders):
            words = [w for w in words_of(folder) if w not in GENERIC]
            if words:
                text = " ".join(words) + " " + text
                break
    return text[:1].upper() + text[1:]


def building_tag(path):
    """Gives the tag of a building, or None for a path that is not a building."""
    if not re.match(r"data/[^/]+/structures?/.+\.nbt$", path) or path.startswith("data/minecraft/"):
        return None
    folders, file_name = split_path(path)
    name = words_of(file_name)
    folder_words = [w for folder in folders for w in words_of(folder)]
    if PARTS & (set(name) | set(folder_words)):
        return None
    return tag_of(name) or (tag_of(words_of(folders[-1])) if folders else None)


class NbtReader:
    """Reads an NBT tag. The arrays of numbers are not important here: the reader skips them."""

    def __init__(self, data):
        self.data = data
        self.position = 0

    def number(self, code, size):
        value = struct.unpack_from(">" + code, self.data, self.position)[0]
        self.position += size
        return value

    def text(self):
        size = self.number("H", 2)
        value = self.data[self.position:self.position + size].decode("utf-8", "replace")
        self.position += size
        return value

    def skip(self, size):
        self.position += self.number("i", 4) * size

    def payload(self, kind):
        numbers = {1: ("b", 1), 2: ("h", 2), 3: ("i", 4), 4: ("q", 8), 5: ("f", 4), 6: ("d", 8)}
        if kind in numbers:
            return self.number(*numbers[kind])
        if kind == 8:
            return self.text()
        if kind in (7, 11, 12):
            return self.skip({7: 1, 11: 4, 12: 8}[kind])
        if kind == 9:
            item = self.number("b", 1)
            return [self.payload(item) for _ in range(self.number("i", 4))]
        if kind == 10:
            result = {}
            while item := self.number("b", 1):
                name = self.text()
                result[name] = self.payload(item)
            return result
        raise ValueError(f"Bad tag: {kind}")


def read_nbt(data):
    if data[:2] == b"\x1f\x8b":
        data = gzip.decompress(data)
    reader = NbtReader(data)
    if reader.number("b", 1) != 10:
        raise ValueError("Not a compound tag")
    reader.text()
    return reader.payload(10)


def building_size(structure, tag):
    """Gives the size of a structure, or None when it is not a complete building of Minecraft blocks."""
    if structure.get("DataVersion", 0) > MAX_DATA_VERSION:
        return None
    palette = [b["Name"] for b in (structure.get("palette") or structure["palettes"][0])]
    if max(structure["size"]) > MAX_SIDE or len(set(palette)) < MIN_BLOCK_TYPES:
        return None
    if any(not name.startswith("minecraft:") for name in palette):
        return None
    connections = 0
    positions = []
    for block in structure["blocks"]:
        name = palette[block["state"]]
        if name not in AIR:
            positions.append(block["pos"])
        if name == "minecraft:jigsaw":
            pool = block.get("nbt", {}).get("pool", "minecraft:empty")
            connections += pool != "minecraft:empty" and not PARTS_OF_POOL & set(words_of(pool))
    if len(positions) < MIN_BLOCKS or connections > MAX_CONNECTIONS:
        return None
    # The mod removes the empty blocks around the building.
    x, y, z = (max(values) - min(values) + 1 for values in zip(*positions))
    # A high and narrow structure that is not a tower is a shaft or a support.
    narrow = tag != "towers" and y > 2 * max(x, z)
    return [x, y, z] if y >= MIN_HEIGHT and min(x, z) >= MIN_WIDTH and not narrow else None


# A connection to one of these pools adds an animal, a person or a decoration, not a part of the building.
PARTS_OF_POOL = set("""villager villagers mob mobs animal animals cat cats golem golems npc npcs entity entities sheep
    cow cows pig pigs horse horses decor decoration decorations feature features tree trees lamp lamps street
    streets""".split())


def data_position(archive, info):
    """Gives the position of the first byte of an entry in its ZIP file."""
    archive.fp.seek(info.header_offset)
    header = archive.fp.read(30)
    name_size, extra_size = struct.unpack_from("<HH", header, 26)
    return info.header_offset + 30 + name_size + extra_size


def buildings_of(file):
    """Gives the buildings of a pack: [name, tag, x, y, z, position, length, compressed, sha256]."""
    result = []
    seen = set()
    with zipfile.ZipFile(file) as archive:
        for info in archive.infolist():
            tag = building_tag(info.filename)
            if tag is None or info.file_size > MAX_STRUCTURE_BYTES or info.compress_type not in (0, 8):
                continue
            data = archive.read(info)
            try:
                size = building_size(read_nbt(data), tag)
            except (ValueError, KeyError, IndexError, TypeError, EOFError, OSError, struct.error, zlib.error):
                continue
            name = name_of(info.filename)
            key = (name, *(size or ()))
            if size is None or key in seen:
                continue
            seen.add(key)
            result.append([name, tag, *size, data_position(archive, info), info.compress_size,
                           info.compress_type == 8, hashlib.sha256(data).hexdigest()])
    return sorted(result, key=lambda b: (b[0], b[5]))


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=60) as answer:
        return answer.read()


def api(path, **parameters):
    # Modrinth allows 300 requests in one minute, for all the processes.
    time.sleep(0.25 * PROCESSES)
    query = "?" + urllib.parse.urlencode(parameters) if parameters else ""
    return json.loads(get(f"{API}/{path}{query}"))


def projects():
    """Finds the packs with an open license."""
    licenses = [f"license:{form}" for name in LICENSES for form in (name, name.lower())]
    facets = json.dumps([["project_type:datapack", "project_type:mod"], ["categories:worldgen"], licenses])
    found = {}
    for word in WORDS:
        offset = 0
        while True:
            page = api("search", query=word, facets=facets, limit=100, offset=offset)
            found.update((hit["project_id"], hit) for hit in page["hits"])
            offset += 100
            if offset >= page["total_hits"]:
                break
    return sorted(found.values(), key=lambda hit: hit["project_id"])


def pack_of(project, cache):
    """Gives the data of a pack, or None when it has no building."""
    versions = api(f"project/{project['project_id']}/version")
    if not versions:
        return None
    version = max(versions, key=lambda v: v["date_published"])
    file = next((f for f in version["files"] if f["primary"]), version["files"][0])
    if file["size"] > MAX_PACK_BYTES or not file["filename"].endswith((".jar", ".zip")):
        return None
    path = cache / f"{file['hashes']['sha1']}.zip"
    if not path.exists():
        path.write_bytes(get(file["url"]))
    if hashlib.sha512(path.read_bytes()).hexdigest() != file["hashes"]["sha512"]:
        path.unlink()
        raise ValueError(f"Bad file: {file['url']}")
    try:
        buildings = buildings_of(path)
    except zipfile.BadZipFile:
        return None
    if not buildings:
        return None
    return {"slug": project["slug"], "title": project["title"], "author": project["author"],
            "license": project["license"], "downloads": project["downloads"], "date": version["date_published"][:10],
            "url": file["url"], "buildings": buildings}


def without_copies(packs):
    """Keeps each structure in the pack with the most downloads only."""
    seen = set()
    result = []
    for pack in sorted(packs, key=lambda p: (-p["downloads"], p["slug"])):
        buildings = [b for b in pack["buildings"] if b[-1] not in seen]
        seen.update(b[-1] for b in buildings)
        if buildings:
            result.append({**pack, "buildings": buildings})
    return sorted(result, key=lambda p: p["slug"])


def write(packs, output):
    """Writes one building on each line, so that a change of the index is easy to read."""
    lines = []
    for pack in packs:
        head = json.dumps({k: v for k, v in pack.items() if k != "buildings"}, ensure_ascii=False)
        rows = ",\n".join(json.dumps(b, ensure_ascii=False, separators=(",", ":")) for b in pack["buildings"])
        lines.append(f'{head[:-1]}, "buildings": [\n{rows}]}}')
    output.write_text('{"packs": [\n' + ",\n".join(lines) + "\n]}\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description="Makes the index of the buildings of Modrinth.")
    parser.add_argument("--cache", type=Path, default=Path("build/modrinth"))
    parser.add_argument("--output", type=Path, default=OUTPUT)
    options = parser.parse_args()
    options.cache.mkdir(parents=True, exist_ok=True)
    found = projects()
    print(f"{len(found)} packs with an open license", flush=True)
    with ProcessPoolExecutor(PROCESSES) as pool:
        packs = [pack for pack in pool.map(partial(pack_of, cache=options.cache), found) if pack]
    packs = without_copies(packs)
    write(packs, options.output)
    print(f"{sum(len(p['buildings']) for p in packs)} buildings in {len(packs)} packs")


if __name__ == "__main__":
    sys.exit(main())

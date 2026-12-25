"""Tests of modrinth_index.py. Run: python3 -m unittest discover -s scripts"""
import hashlib
import json
import struct
import tempfile
import unittest
import zipfile
import zlib
from pathlib import Path

import modrinth_index as index


def tag(kind, name, payload):
    return bytes([kind]) + struct.pack(">H", len(name)) + name.encode() + payload


def text(value):
    return struct.pack(">H", len(value)) + value.encode()


def number_list(values):
    return bytes([3]) + struct.pack(">i", len(values)) + b"".join(struct.pack(">i", v) for v in values)


def compound_list(items):
    return bytes([10]) + struct.pack(">i", len(items)) + b"".join(item + b"\0" for item in items)


def house(material="minecraft:oak_planks", pool=None, height=6):
    """Makes the NBT data of a full block of 6 x height x 6, inside an empty border."""
    names = ["minecraft:air", material, "minecraft:stone", "minecraft:glass", "minecraft:oak_door",
             "minecraft:oak_log", "minecraft:jigsaw"]
    blocks = [tag(3, "state", struct.pack(">i", 1 + (x + y + z) % 5)) + tag(9, "pos", number_list([x + 1, y, z + 1]))
              for x in range(6) for y in range(height) for z in range(6)]
    blocks.append(tag(3, "state", struct.pack(">i", 0)) + tag(9, "pos", number_list([0, 0, 0])))
    if pool:
        blocks += 2 * [tag(3, "state", struct.pack(">i", 6)) + tag(9, "pos", number_list([0, 0, 0]))
                       + tag(10, "nbt", tag(8, "pool", text(pool)) + b"\0")]
    return tag(10, "", tag(3, "DataVersion", struct.pack(">i", 3955))
               + tag(9, "size", number_list([8, height, 8]))
               + tag(9, "palette", compound_list([tag(8, "Name", text(name)) for name in names]))
               + tag(9, "blocks", compound_list(blocks)) + b"\0")


class PathTest(unittest.TestCase):
    def test_the_name_or_the_folder_gives_the_tag(self):
        self.assertEqual("houses", index.building_tag("data/a/structure/oak_house_2.nbt"))
        self.assertEqual("houses", index.building_tag("data/a/structures/houses/birch_3.nbt"))
        self.assertEqual("shops", index.building_tag("data/a/structure/village/houses/plains_weaponsmith.nbt"))
        self.assertEqual("churches", index.building_tag("data/a/structure/churches/big.nbt"))
        self.assertEqual("towers", index.building_tag("data/a/structure/WatchTower.nbt"))

    def test_a_part_and_a_file_of_minecraft_are_not_buildings(self):
        for path in ("data/a/structure/house_roof.nbt", "data/a/structure/tower/top/1.nbt",
                     "data/a/structure/village/zombie/house_1.nbt", "data/a/structure/oak_tree.nbt",
                     "data/minecraft/structure/village/house_1.nbt", "data/a/loot_table/house.json"):
            self.assertIsNone(index.building_tag(path), path)

    def test_a_general_name_gets_the_name_of_the_folder(self):
        self.assertEqual("Oak house 2", index.name_of("data/a/structure/village/oak_house_2.nbt"))
        self.assertEqual("Swamp small house 1", index.name_of("data/a/structure/swamp/houses/small_house_1.nbt"))
        self.assertEqual("House 1", index.name_of("data/a/structure/house_1.nbt"))


class StructureTest(unittest.TestCase):
    @staticmethod
    def size(data, kind="houses"):
        return index.building_size(index.read_nbt(data), kind)

    def test_the_size_has_no_empty_border(self):
        self.assertEqual([6, 6, 6], self.size(house()))

    def test_an_incomplete_or_modded_structure_is_refused(self):
        self.assertIsNone(self.size(house(material="create:shaft")))
        self.assertIsNone(self.size(house(pool="a:tower/next")))
        self.assertIsNone(self.size(house(height=4)))
        self.assertIsNone(self.size(house(height=20)))

    def test_a_connection_to_an_animal_is_allowed(self):
        self.assertEqual([6, 6, 6], self.size(house(pool="a:village/villagers")))
        self.assertEqual([6, 20, 6], self.size(house(height=20), "towers"))


class PackTest(unittest.TestCase):
    def test_the_index_gives_the_bytes_of_the_structure(self):
        with tempfile.TemporaryDirectory() as folder:
            pack = Path(folder) / "pack.zip"
            with zipfile.ZipFile(pack, "w", zipfile.ZIP_DEFLATED) as archive:
                archive.writestr("pack.mcmeta", "{}")
                archive.writestr("data/a/structure/oak_house.nbt", house())
                archive.writestr("data/a/structure/bad_house.nbt", b"bad")
            [[name, kind, *size, position, length, compressed, sha256]] = index.buildings_of(pack)
            self.assertEqual(("Oak house", "houses", [6, 6, 6], True), (name, kind, size, compressed))
            data = zlib.decompress(pack.read_bytes()[position:position + length], -15)
            self.assertEqual(house(), data)
            self.assertEqual(sha256, hashlib.sha256(data).hexdigest())

    def test_a_copy_stays_in_the_pack_with_the_most_downloads(self):
        packs = [{"slug": "a", "downloads": 1, "buildings": [["Copy", "x"], ["Own", "y"]]},
                 {"slug": "b", "downloads": 9, "buildings": [["First", "x"]]},
                 {"slug": "c", "downloads": 0, "buildings": [["Copy", "x"]]}]
        result = index.without_copies(packs)
        self.assertEqual([("a", [["Own", "y"]]), ("b", [["First", "x"]])],
                         [(p["slug"], p["buildings"]) for p in result])

    def test_the_file_has_one_building_on_each_line(self):
        with tempfile.TemporaryDirectory() as folder:
            file = Path(folder) / "index.json"
            packs = [{"slug": "a", "title": "Été", "buildings": [["One", "x"], ["Two", "y"]]}]
            index.write(packs, file)
            self.assertEqual({"packs": packs}, json.loads(file.read_text(encoding="utf-8")))
            self.assertIn('\n["One","x"],\n["Two","y"]]}', file.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()

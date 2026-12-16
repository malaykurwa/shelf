"""Keeps docs/MAP.md true to the code.

    python3 test_map.py --write          refresh the "Uses" and "Used by" lines
    python3 test_map.py impact Store     what a change to Store can reach
    python3 -m unittest                  fail if the map is out of date (part of `check`)
"""
import pathlib
import re
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[4]
SRC = ROOT / "app/src/main/java/dev/malay/shelf"
MAP = ROOT / "docs/MAP.md"


def edges():
    """Class name -> the Shelf classes its code names (comments and strings do not count)."""
    code = {}
    for f in sorted(SRC.glob("*.java")):
        s = re.sub(r'"(?:\\.|[^"\\])*"', '""', f.read_text())
        code[f.stem] = re.sub(r"//[^\n]*|/\*.*?\*/", "", s, flags=re.S)
    return {a: [b for b in code if b != a and re.search(r"\b%s\b" % b, text)] for a, text in code.items()}


def lines(name, uses):
    used_by = [a for a in uses if name in uses[a]]
    return "Uses: %s\nUsed by: %s\n" % (", ".join(uses[name]) or "nothing", ", ".join(used_by) or "Android only")


def refreshed(text, uses):
    for name in uses:
        text = re.sub(r"(### %s\n)Uses: .*\nUsed by: .*\n" % name, lambda m: m[1] + lines(name, uses), text)
    return text


def impact(name, uses):
    """Who names this class, then who names those, ring by ring."""
    seen, ring, rings = {name}, [name], []
    while ring:
        ring = [a for a in uses if a not in seen and set(uses[a]) & set(ring)]
        seen.update(ring)
        if ring:
            rings.append(ring)
    return rings


class MapTest(unittest.TestCase):
    def test_every_class_has_an_entry(self):
        entries = re.findall(r"^### (\w+)$", MAP.read_text(), re.M)
        self.assertEqual(sorted(edges()), sorted(entries), "add or remove the entry in docs/MAP.md")

    def test_relationships_match_the_code(self):
        text = MAP.read_text()
        self.assertEqual(refreshed(text, edges()), text, "run test_map.py --write, then re-read what changed")


if __name__ == "__main__":
    if sys.argv[1:] == ["--write"]:
        MAP.write_text(refreshed(MAP.read_text(), edges()))
    elif sys.argv[1:2] == ["impact"]:
        for i, ring in enumerate(impact(sys.argv[2], edges()), 1):
            print("%d: %s" % (i, " ".join(ring)))
    else:
        unittest.main()

"""Unit tests for uitree.py. Run: python3 -m unittest discover -s .claude/skills/verify-shelf/scripts"""
import io
import os
import unittest
from contextlib import redirect_stdout

import uitree

FIXTURE = os.path.join(os.path.dirname(__file__), "fixtures", "drawer-search.xml")


def run(args, stdin_text):
    import sys
    old, sys.stdin = sys.stdin, io.StringIO(stdin_text)
    out = io.StringIO()
    try:
        with redirect_stdout(out):
            code = uitree.main(args)
    finally:
        sys.stdin = old
    return code, out.getvalue().strip()


class UiTreeTest(unittest.TestCase):
    """The fixture is a real dump: Shelf's drawer searching "chr"."""

    @classmethod
    def setUpClass(cls):
        with open(FIXTURE, encoding="utf-8") as f:
            cls.dump = f.read()

    def test_list_shows_each_labelled_element_with_its_centre(self):
        code, out = run(["list"], self.dump)
        self.assertEqual(code, 0)
        self.assertEqual(out.splitlines(), ["chr @466,232", "More options @975,232", "Chrome @124,464"])

    def test_find_by_desc_prints_centre(self):
        self.assertEqual(run(["find", "--desc", "Chrome"], self.dump), (0, "124 464"))

    def test_find_by_text_and_prefix(self):
        self.assertEqual(run(["find", "--text", "chr"], self.dump), (0, "466 232"))
        self.assertEqual(run(["find", "--text-prefix", "ch"], self.dump), (0, "466 232"))

    def test_missing_element_exits_1_without_output(self):
        self.assertEqual(run(["find", "--desc", "Clock"], self.dump), (1, ""))

    def test_rejects_input_without_xml(self):
        with self.assertRaises(ValueError):
            uitree.parse("ERROR: could not get idle state.")


if __name__ == "__main__":
    unittest.main()

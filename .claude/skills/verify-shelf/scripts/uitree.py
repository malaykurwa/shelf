#!/usr/bin/env python3
"""Turn a `uiautomator dump` into something an agent can act on cheaply.

    uitree.py list  < dump.xml                    # one line per labelled element: label @x,y
    uitree.py find --desc Chrome < dump.xml       # prints "x y" (centre) or exits 1
    uitree.py find --text "Organize apps" < dump.xml
    uitree.py find --text-prefix "+" < dump.xml

Labels: an element's accessibility description, else its text. The dump holds the focused app window only.
"""
import argparse
import re
import sys
import xml.etree.ElementTree as ET

BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")


def parse(xml_text):
    """Nodes as dicts: text, desc, cls, pkg, bounds (l, t, r, b). Tolerates the dump's trailing status line."""
    start, end = xml_text.find("<?xml"), xml_text.rfind(">")
    if start < 0 or end < 0:
        raise ValueError("no XML in input")
    root = ET.fromstring(xml_text[start:end + 1])
    nodes = []
    for n in root.iter("node"):
        m = BOUNDS.match(n.get("bounds", ""))
        if not m:
            continue
        nodes.append({
            "text": n.get("text", ""),
            "desc": n.get("content-desc", ""),
            "cls": n.get("class", ""),
            "pkg": n.get("package", ""),
            "bounds": tuple(int(v) for v in m.groups()),
        })
    return nodes


def center(node):
    l, t, r, b = node["bounds"]
    return (l + r) // 2, (t + b) // 2


def visible(node):
    l, t, r, b = node["bounds"]
    return r > l and b > t


def find(nodes, desc=None, text=None, text_prefix=None):
    for n in nodes:
        if not visible(n):
            continue
        if desc is not None and n["desc"] == desc:
            return n
        if text is not None and n["text"] == text:
            return n
        if text_prefix is not None and n["text"].startswith(text_prefix):
            return n
    return None


def labelled(nodes):
    out = []
    for n in nodes:
        label = n["desc"] or n["text"]
        if label and visible(n):
            x, y = center(n)
            out.append("%s @%d,%d" % (label.replace("\n", " "), x, y))
    return out


def main(argv=None):
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("list")
    f = sub.add_parser("find")
    g = f.add_mutually_exclusive_group(required=True)
    g.add_argument("--desc")
    g.add_argument("--text")
    g.add_argument("--text-prefix")
    a = p.parse_args(argv)
    nodes = parse(sys.stdin.read())
    if a.cmd == "list":
        print("\n".join(labelled(nodes)))
        return 0
    n = find(nodes, desc=a.desc, text=a.text, text_prefix=a.text_prefix)
    if n is None:
        return 1
    print("%d %d" % center(n))
    return 0


if __name__ == "__main__":
    sys.exit(main())

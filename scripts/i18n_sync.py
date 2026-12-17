#!/usr/bin/env python3
"""Sync and verify all 13 localized strings.xml files for SpectraS."""

from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES_DIR = ROOT / "app" / "src" / "main" / "res"

LOCALES = [
    ("en", "values"),
    ("tr", "values-tr"),
    ("ar", "values-ar"),
    ("de", "values-de"),
    ("es", "values-es"),
    ("fr", "values-fr"),
    ("hi", "values-hi"),
    ("in", "values-in"),
    ("ja", "values-ja"),
    ("ko", "values-ko"),
    ("pt", "values-pt"),
    ("ru", "values-ru"),
    ("zh-rCN", "values-zh-rCN"),
]


def parse_keys(xml_path: Path) -> tuple[list[str], list[str]]:
    tree = ET.parse(xml_path)
    root = tree.getroot()
    seen: set[str] = set()
    dups: list[str] = []
    keys: list[str] = []
    for child in root:
        name = child.attrib.get("name")
        if not name:
            continue
        if name in seen:
            dups.append(name)
        else:
            seen.add(name)
            keys.append(name)
    return keys, dups


def escape_android_xml_text(value: str) -> str:
    escaped = (
        value.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
    )
    # Escape unescaped apostrophes and double quotes for Android aapt2 strings.xml
    escaped = re.sub(r"(?<!\\)'", r"\\'", escaped)
    escaped = re.sub(r'(?<!\\)"', r'\\"', escaped)
    return escaped


def cmd_check() -> int:
    base_path = RES_DIR / "values" / "strings.xml"
    if not base_path.exists():
        print(f"ERROR: Missing base file {base_path}", file=sys.stderr)
        return 1

    base_keys_list, base_dups = parse_keys(base_path)
    base_keys = set(base_keys_list)
    errors = 0

    if base_dups:
        print(f"ERROR [values]: duplicate keys: {', '.join(sorted(base_dups))}", file=sys.stderr)
        errors += 1

    for code, folder in LOCALES:
        p = RES_DIR / folder / "strings.xml"
        if not p.exists():
            print(f"ERROR [{folder}]: missing {p}", file=sys.stderr)
            errors += 1
            continue
        try:
            keys_list, dups = parse_keys(p)
        except ET.ParseError as exc:
            print(f"ERROR [{folder}]: XML parse error: {exc}", file=sys.stderr)
            errors += 1
            continue
        keys = set(keys_list)
        if dups:
            print(f"ERROR [{folder}]: duplicate keys: {', '.join(sorted(dups))}", file=sys.stderr)
            errors += 1
        missing = sorted(base_keys - keys)
        extra = sorted(keys - base_keys)
        if missing:
            print(f"ERROR [{folder}] ({code}): missing {len(missing)} keys: {', '.join(missing[:10])}", file=sys.stderr)
            errors += 1
        if extra:
            print(f"ERROR [{folder}] ({code}): extra {len(extra)} keys: {', '.join(extra[:10])}", file=sys.stderr)
            errors += 1

    if errors:
        return 1
    print(f"i18n OK: 13/13 locales synced cleanly ({len(base_keys)} keys each).")
    return 0


def cmd_upsert(key: str, raw_map: dict[str, str]) -> int:
    if not re.match(r"^[a-zA-Z_][a-zA-Z0-9_]*$", key):
        print(f"ERROR: Invalid string key {key!r}", file=sys.stderr)
        return 1

    resolved: dict[str, str] = {}
    for code, folder in LOCALES:
        if code in raw_map:
            resolved[folder] = raw_map[code]
        elif folder in raw_map:
            resolved[folder] = raw_map[folder]
        else:
            print(f"ERROR: Missing translation for locale '{code}' ('{folder}')", file=sys.stderr)
            return 1

    pattern = re.compile(rf'^([ \t]*)<string\s+name="{re.escape(key)}">.*?</string>\s*$', re.M | re.S)
    updated = 0
    inserted = 0

    for _, folder in LOCALES:
        p = RES_DIR / folder / "strings.xml"
        text = p.read_text(encoding="utf-8")
        xml_val = escape_android_xml_text(resolved[folder])
        new_line = f'    <string name="{key}">{xml_val}</string>'
        if pattern.search(text):
            new_text = pattern.sub(new_line, text, count=1)
            updated += 1
        else:
            idx = text.rfind("</resources>")
            if idx == -1:
                print(f"ERROR [{folder}]: missing </resources> closing tag", file=sys.stderr)
                return 1
            prefix = text[:idx].rstrip() + "\n"
            new_text = prefix + new_line + "\n" + text[idx:]
            inserted += 1
        p.write_text(new_text, encoding="utf-8")
        ET.parse(p)  # Validate resulting XML immediately

    print(f"Upserted '{key}' across 13 locales (updated={updated}, inserted={inserted}).")
    return cmd_check()


def main() -> int:
    parser = argparse.ArgumentParser(description="SpectraS 13-locale strings.xml checker and atomic upserter")
    sub = parser.add_subparsers(dest="cmd", required=True)
    sub.add_parser("check", help="Validate XML and full key parity across all 13 locales")

    up = sub.add_parser("upsert", help="Update or insert a string key across all 13 locales")
    up.add_argument("--key", required=True, help="Resource string key name")
    grp = up.add_mutually_exclusive_group(required=True)
    grp.add_argument("--values-json", help="JSON object mapping locale codes ('en','tr',... or 'values','values-tr',...) to values")
    grp.add_argument("--file", help="Path to JSON file containing locale-to-string mapping")

    args = parser.parse_args()
    if args.cmd == "check":
        return cmd_check()
    if args.cmd == "upsert":
        raw = json.loads(args.values_json if args.values_json else Path(args.file).read_text(encoding="utf-8"))
        if not isinstance(raw, dict):
            print("ERROR: JSON payload must be an object", file=sys.stderr)
            return 1
        return cmd_upsert(args.key, {str(k): str(v) for k, v in raw.items()})
    return 1


if __name__ == "__main__":
    raise SystemExit(main())

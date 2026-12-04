#!/usr/bin/env python3
"""Best-effort package and launcher-label replacement in an Apktool-decoded project."""
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ANDROID_NS = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", ANDROID_NS)

def main():
    if len(sys.argv) != 4:
        raise SystemExit("usage: parallel_clone.py DECODED_DIR APP_NAME NEW_PACKAGE_ID")
    root = pathlib.Path(sys.argv[1])
    app_name = sys.argv[2].strip()
    new_package = sys.argv[3].strip()

    if not root.is_dir():
        raise SystemExit("Decoded project directory not found")
    if not app_name or len(app_name) > 80 or any(ord(char) < 32 for char in app_name):
        raise SystemExit("App name must contain 1-80 printable characters")
    if not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", new_package):
        raise SystemExit("Invalid package ID")

    manifest = root / "AndroidManifest.xml"
    if not manifest.exists():
        raise SystemExit("AndroidManifest.xml missing after decode")
    tree = ET.parse(manifest)
    mroot = tree.getroot()
    old_package = mroot.attrib.get("package")
    if not old_package:
        raise SystemExit("Could not determine original package ID")
    if old_package == new_package:
        raise SystemExit("New package ID must differ from the original package ID")
    mroot.set("package", new_package)

    app = mroot.find("application")
    if app is None:
        raise SystemExit("Manifest has no application element")
    app.set(f"{{{ANDROID_NS}}}label", app_name)
    tree.write(manifest, encoding="utf-8", xml_declaration=True)

    old_slash, new_slash = old_package.replace(".", "/"), new_package.replace(".", "/")
    suffixes = {".smali", ".xml", ".yml", ".txt", ".json", ".properties", ".java", ".kt", ".pro", ".cfg"}
    changed = 0
    for path in root.rglob("*"):
        if not path.is_file() or path == manifest or path.suffix.lower() not in suffixes:
            continue
        try:
            original = path.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue
        updated = original.replace(old_package, new_package).replace(old_slash, new_slash)
        if updated != original:
            path.write_text(updated, encoding="utf-8")
            changed += 1

    print(f"Original package: {old_package}")
    print(f"New package: {new_package}")
    print(f"Updated decoded text files: {changed}")
    print("Review app-specific authorities, SDK settings and signature-dependent services.")

if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Writes latest.json, which tells installed copies of SmartForm that there is a new version.

    scripts/latest_json.py <version> <folder>

The folder holds the release's APKs and whats-new.txt. Every line of that file that starts with "- "
is shown in the app, so keep them few and short. Attach latest.json to the GitHub release together
with the APKs. Without it, nobody hears about the update.
"""
import hashlib
import json
import pathlib
import re
import sys

MIN_SDK = 26
ABIS = ("arm64-v8a", "armeabi-v7a", "universal")


def main():
    version, folder = sys.argv[1], pathlib.Path(sys.argv[2])
    if not re.fullmatch(r"\d+(\.\d+){1,3}", version):
        sys.exit(f"{version} isn't a version number")
    notes = [line[2:].strip() for line in (folder / "whats-new.txt").read_text().splitlines() if line.startswith("- ")]
    if not notes:
        sys.exit('whats-new.txt has no lines that start with "- "')
    files = {}
    for abi in ABIS:
        apk = folder / f"SmartForm-{abi}.apk"
        data = apk.read_bytes()
        files[abi] = {"name": apk.name, "size": len(data), "sha256": hashlib.sha256(data).hexdigest()}
    latest = {"version": version, "minSdk": MIN_SDK, "notes": notes, "files": files}
    (folder / "latest.json").write_text(json.dumps(latest, indent=2, ensure_ascii=False) + "\n")
    print(f"{folder / 'latest.json'}: {version}, {len(notes)} notes")


if __name__ == "__main__":
    main()

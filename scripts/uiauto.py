#!/usr/bin/env python3
"""Small UIAutomator helper for the GitHub Actions emulator smoke test.

Usage:
    python3 scripts/uiauto.py exists "Some text" [timeout-seconds]
    python3 scripts/uiauto.py tap "Some text" [timeout-seconds]

It dumps the current UI hierarchy with `uiautomator`, finds a node whose
text exactly matches the label, and (for `tap`) taps its centre with `adb
shell input tap`. No Appium / extra Python packages required.
"""

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def dump_ui():
    last_error = None
    for _ in range(6):
        subprocess.run(
            ["adb", "shell", "uiautomator", "dump", "/sdcard/window.xml"],
            check=False,
            capture_output=True,
            text=True,
        )
        pulled = subprocess.run(
            ["adb", "pull", "/sdcard/window.xml", "window.xml"],
            check=False,
            capture_output=True,
            text=True,
        )
        if pulled.returncode == 0:
            try:
                return ET.parse("window.xml").getroot()
            except ET.ParseError as exc:  # dump can be empty right after a transition
                last_error = exc
        time.sleep(1)
    raise SystemExit(f"uiautomator dump failed: {last_error}")


def find_center(root, label):
    for node in root.iter("node"):
        if node.get("text") == label:
            bounds = [int(n) for n in re.findall(r"\d+", node.get("bounds", ""))]
            if len(bounds) == 4:
                return (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2
    return None


def visible_texts(root):
    return sorted({n.get("text") for n in root.iter("node") if n.get("text")})


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)

    command = sys.argv[1]
    label = sys.argv[2]
    timeout = float(sys.argv[3]) if len(sys.argv) > 3 else 15.0
    deadline = time.time() + timeout

    while True:
        root = dump_ui()
        center = find_center(root, label)
        if center is not None:
            if command == "tap":
                subprocess.run(
                    ["adb", "shell", "input", "tap", str(center[0]), str(center[1])],
                    check=True,
                )
            print(f"OK: '{label}' at {center}")
            return
        texts = visible_texts(root)
        if any("isn't responding" in t.lower() for t in texts):
            dismiss = find_center(root, "Wait") or find_center(root, "Close app")
            if dismiss is not None:
                print(f"Dismissing system ANR dialog at {dismiss}")
                subprocess.run(
                    ["adb", "shell", "input", "tap", str(dismiss[0]), str(dismiss[1])],
                    check=False,
                )
                time.sleep(1.5)
                continue
        if time.time() >= deadline:
            print(f"ERROR: '{label}' not found. Visible text:", file=sys.stderr)
            for text in texts:
                print(f"  - {text}", file=sys.stderr)
            raise SystemExit(1)
        time.sleep(1)


if __name__ == "__main__":
    main()

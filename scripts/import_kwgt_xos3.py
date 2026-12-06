#!/usr/bin/env python3
import json
import sys
import zipfile
from pathlib import Path

kwgt_path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("/sdcard/Download/Telegram/Homescreen_clock_IMG_xos3.kwgt")
out_dir = Path("app/src/main/assets/kwgt_xos3")
out_dir.mkdir(parents=True, exist_ok=True)

if not kwgt_path.exists():
    print(f"KWGT file not found at {kwgt_path}")
    sys.exit(1)

with zipfile.ZipFile(kwgt_path, "r") as zf:
    preset = json.loads(zf.read("preset.json").decode("utf-8"))
    globals_list = preset["preset_root"]["viewgroup_items"][0]["globals_list"]
    count = 0
    for digit in "0123456789":
        entry = globals_list.get(digit)
        if not entry:
            continue
        val = entry["value"].replace("kfile://org.kustom.provider/", "")
        if val in zf.namelist():
            (out_dir / f"{digit}.png").write_bytes(zf.read(val))
            count += 1
    print(f"Imported {count}/10 XOS3 clock digit bitmaps into {out_dir}")

"""Empaqueta libVigia.so como .levipack (zip con manifest.json) para LeviLauncher."""
import json
import sys
import zipfile
from pathlib import Path

library, icon, output = map(Path, sys.argv[1:4])
manifest = {
    "type": "preload-native",
    "name": "Vigia",
    "author": "erickzgcs",
    "description": "Panel de jugadores y coordenadas para moderar tu server (1.26.71).",
    "version": "0.1.0",
    "entry": library.name,
    "icon": "icon.png",
    "overwrite_files": ["icon.png"],
    "overwrite_folders": [],
}
output.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("manifest.json", json.dumps(manifest, indent=2, ensure_ascii=False) + "\n")
    z.write(library, library.name)
    z.write(icon, "icon.png")
print(output.resolve())

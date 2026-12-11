#!/usr/bin/env python3
"""Fetch hash-pinned public test samples; never include them in the production APK."""
from pathlib import Path
import hashlib
import shutil
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
SAMPLES = (
    ("portrait.png", "astronaut.png", "88431cd9653ccd539741b555fb0a46b61558b301d4110412b5bc28b5e3ea6cb5"),
    ("clutter.png", "coffee.png", "cc02f8ca188b167c775a7101b5d767d1e71792cf762c33d6fa15a4599b5a8de7"),
)
BASE = "https://raw.githubusercontent.com/scikit-image/scikit-image/v0.24.0/skimage/data/"

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def main():
    fixtures = ROOT / "fixtures"
    assets = ROOT / "app/src/androidTest/assets"
    fixtures.mkdir(exist_ok=True)
    assets.mkdir(parents=True, exist_ok=True)
    for local, remote, expected in SAMPLES:
        target = fixtures / local
        if not target.is_file() or digest(target) != expected:
            with urllib.request.urlopen(BASE + remote, timeout=30) as response:
                data = response.read(8 * 1024 * 1024 + 1)
            if len(data) > 8 * 1024 * 1024 or hashlib.sha256(data).hexdigest() != expected:
                raise RuntimeError("Unexpected upstream fixture bytes: " + remote)
            temporary = target.with_suffix(".download")
            temporary.write_bytes(data)
            temporary.replace(target)
        destination = assets / local
        shutil.copyfile(target, destination)
        if digest(destination) != expected:
            raise RuntimeError("Test asset verification failed: " + local)
        print("Verified " + local)
    print("Fixtures ready; see docs/TESTING.md for device test preconditions.")

if __name__ == "__main__":
    main()

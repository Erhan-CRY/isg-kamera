#!/usr/bin/env python3
"""Download the small, pinned build toolchain used by build_apk.py.

Only Python, Node/npm and internet access to PyPI, npm and GitHub are required.
No Android Studio installation is needed. Generated files stay in android/.build.
"""
import base64
import io
import json
import os
import shutil
import subprocess
import sys
import tarfile
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / ".build"
TOOLS = BUILD / "tools"
PYLIB = BUILD / "pylib"
NPM = BUILD / "npm"


def fetch(url, timeout=180):
    print("Downloading", url)
    return urllib.request.urlopen(url, timeout=timeout).read()


def github_blob(repo, sha):
    data = json.loads(fetch("https://api.github.com/repos/%s/git/blobs/%s" % (repo, sha)))
    return base64.b64decode(data["content"])


def github_file(repo, path):
    meta = json.loads(fetch("https://api.github.com/repos/%s/contents/%s" % (repo, path)))
    return github_blob(repo, meta["sha"])


def main():
    TOOLS.mkdir(parents=True, exist_ok=True)
    PYLIB.mkdir(parents=True, exist_ok=True)
    NPM.mkdir(parents=True, exist_ok=True)
    subprocess.check_call([sys.executable, "-m", "pip", "install", "--quiet", "--target",
                           str(PYLIB), "jdk4py", "aapt2"])
    subprocess.check_call(["npm", "pack", "--silent", "aapt@0.0.1", "dataslope-tools-jar@1.0.0"],
                          cwd=str(NPM))
    for archive in NPM.glob("*.tgz"):
        with tarfile.open(archive, "r:gz") as tar:
            for member in tar.getmembers():
                if member.name.endswith("/linux/aapt/lib/dx.jar"):
                    (TOOLS / "dx.jar").write_bytes(tar.extractfile(member).read())
                if member.name.endswith("/tools.jar"):
                    (TOOLS / "tools.jar").write_bytes(tar.extractfile(member).read())
    aapt2 = PYLIB / "aapt2" / "bin" / ("Windows" if os.name == "nt" else
                                         "Darwin" if sys.platform == "darwin" else "Linux") / (
        "aapt2.exe" if os.name == "nt" else "aapt2")
    shutil.copyfile(aapt2, TOOLS / ("aapt2.exe" if os.name == "nt" else "aapt2"))
    if os.name != "nt":
        (TOOLS / "aapt2").chmod(0o755)
    # The Java runtime comes from the jdk4py wheel.
    runtime = PYLIB / "jdk4py" / "java-runtime"
    if runtime.exists():
        target = TOOLS / "java-runtime"
        if target.exists():
            shutil.rmtree(target)
        shutil.copytree(runtime, target)
    # Android API 35 for compilation; API 29 resources are used by aapt2 2.19.
    android35 = TOOLS / "android-35.jar"
    if not android35.exists():
        android35.write_bytes(github_blob("Sable/android-platforms",
                                          "2d6652edf0fb6046a23638f3a2f2c6246c745b08"))
    android29 = TOOLS / "android-29.jar"
    if not android29.exists():
        android29.write_bytes(github_blob("Sable/android-platforms",
                                          "345dd115e9a1d94a55754751f899fb436476674a"))
    apksigner = TOOLS / "apksigner.jar"
    if not apksigner.exists():
        apksigner.write_bytes(github_file("patrickfav/uber-apk-signer",
                                          "src/main/resources/lib/apksigner_33_0_2.jar"))
    print("Toolchain ready in", TOOLS)
    print("Build with: python android/build_apk.py")


if __name__ == "__main__":
    main()
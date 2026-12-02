#!/usr/bin/env python3
"""Build MEKOTEK GOZ without Android Studio.

The normal path is `python android/tools/bootstrap_tools.py` followed by
`python android/build_apk.py`. For a prepared toolchain use --tools-dir and --java.
"""
import argparse
import hashlib
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
APP = ROOT / "app" / "src" / "main"
BUILD = ROOT / ".build" / "apk"


def run(command, cwd=None):
    print("+ " + " ".join(str(x) for x in command))
    subprocess.check_call([str(x) for x in command], cwd=cwd)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--tools-dir", default=os.environ.get("MEKOTEK_ANDROID_TOOLS", str(ROOT / ".build" / "tools")))
    parser.add_argument("--java", default=os.environ.get("MEKOTEK_JAVA", ""))
    parser.add_argument("--keystore", default=str(ROOT / ".build" / "mekotek-goz-release.jks"))
    parser.add_argument("--keystore-pass", default=os.environ.get("MEKOTEK_KEYSTORE_PASS", "MekotekGoz2026!"))
    parser.add_argument("--output", default=str(ROOT / "dist" / "MekotekGoz-1.0.0.apk"))
    args = parser.parse_args()

    tools = Path(args.tools_dir)
    java = Path(args.java) if args.java else tools / "java-runtime" / "bin" / ("java.exe" if os.name == "nt" else "java")
    if not java.exists():
        java = Path(shutil.which("java") or "")
    required = [tools / "aapt2", tools / "android-29.jar", tools / "android-35.jar",
                tools / "dx.jar", tools / "tools.jar", tools / "apksigner.jar"]
    missing = [str(p) for p in required if not p.exists()]
    if not java or not Path(java).exists():
        missing.append("Java runtime (run bootstrap_tools.py)")
    if missing:
        raise SystemExit("Missing build tools:\n  " + "\n  ".join(missing) +
                         "\nRun: python android/tools/bootstrap_tools.py")

    if BUILD.exists():
        shutil.rmtree(BUILD)
    (BUILD / "classes").mkdir(parents=True)
    (BUILD / "dex").mkdir(parents=True)

    aapt2 = tools / "aapt2"
    if os.name != "nt":
        aapt2.chmod(0o755)
    compiled = BUILD / "compiled-res.zip"
    unsigned = BUILD / "app-unsigned.apk"
    run([aapt2, "compile", "--dir", APP / "res", "-o", compiled])
    run([aapt2, "link", "-o", unsigned, "-I", tools / "android-29.jar",
         "--manifest", APP / "AndroidManifest.xml", "-A", APP / "assets",
         "--min-sdk-version", "24", "--target-sdk-version", "35",
         "--version-code", "1", "--version-name", "1.0.0", compiled])

    sources = list((APP / "java").rglob("*.java"))
    run([java, "-cp", tools / "tools.jar", "com.sun.tools.javac.Main",
         "-source", "1.7", "-target", "1.7", "-encoding", "UTF-8",
         "-bootclasspath", tools / "android-35.jar", "-d", BUILD / "classes"] + sources)
    dex_file = BUILD / "classes.dex"
    run([java, "-Xmx768m", "-cp", tools / "dx.jar", "com.android.dx.command.Main",
         "--dex", "--output", dex_file, BUILD / "classes"])
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as apk:
        apk.write(dex_file, "classes.dex")

    keystore = Path(args.keystore)
    if not keystore.exists():
        keystore.parent.mkdir(parents=True, exist_ok=True)
        keytool = Path(java).parent / ("keytool.exe" if os.name == "nt" else "keytool")
        run([keytool, "-genkeypair", "-keystore", keystore, "-storepass", args.keystore_pass,
             "-keypass", args.keystore_pass, "-alias", "mekotekgoz", "-keyalg", "RSA",
             "-keysize", "2048", "-validity", "10000",
             "-dname", "CN=MEKOTEK GOZ, OU=Mobil, O=MEKOTEK, L=Istanbul, C=TR"])

    signed = BUILD / "MekotekGoz-signed.apk"
    run([java, "-jar", tools / "apksigner.jar", "sign",
         "--v1-signing-enabled", "true", "--v2-signing-enabled", "true",
         "--v3-signing-enabled", "true", "--v4-signing-enabled", "false",
         "--ks", keystore, "--ks-key-alias", "mekotekgoz",
         "--ks-pass", "pass:" + args.keystore_pass,
         "--key-pass", "pass:" + args.keystore_pass,
         "--out", signed, unsigned])
    run([java, "-jar", tools / "apksigner.jar", "verify", "--verbose", signed])

    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(signed, output)
    digest = hashlib.sha256(output.read_bytes()).hexdigest()
    print("\nAPK: %s\nSize: %.2f MB\nSHA-256: %s" %
          (output, output.stat().st_size / 1024 / 1024, digest))


if __name__ == "__main__":
    main()
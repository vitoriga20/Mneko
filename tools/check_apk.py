#!/usr/bin/env python3
"""Check the actual APKs (including stale outputs) before distribution."""
import argparse
import hashlib
import io
import json
import sys
import zipfile
from pathlib import Path

MACHINES = {"arm64-v8a": 183, "armeabi-v7a": 40, "x86": 3, "x86_64": 62}
LIBS = {"librime_jni.so", "libvosk.so", "libjnidispatch.so"}


def check(path):
    with zipfile.ZipFile(path) as apk:
        names = set(apk.namelist())
        abis = {n.split("/")[1] for n in names if n.startswith("lib/") and n.endswith(".so")}
        if len(abis) != 1 or not abis.issubset(MACHINES):
            raise ValueError(f"expected a single supported ABI, found {abis}")
        abi = abis.pop()
        for lib in sorted(LIBS):
            with apk.open(f"lib/{abi}/{lib}") as stream:
                header = stream.read(20)
            if header[:4] != b"\x7fELF" or int.from_bytes(header[18:20], "little") != MACHINES[abi]:
                raise ValueError(f"{lib} does not match {abi}")
        manifest = apk.read("AndroidManifest.xml")
        if any("android.permission.INTERNET".encode(enc) in manifest for enc in ("utf8", "utf-16-le")):
            raise ValueError("unexpected INTERNET permission")
        config = json.loads(apk.read("assets/mneko/mneko_config.json"))
        if config["debug_log"]:
            raise ValueError("debug_log must be disabled")
        model = config["emotion"]["model"]
        if model["enabled"] and hashlib.sha256(apk.read("assets/" + model["asset"])).hexdigest() != model["sha256"]:
            raise ValueError("emotion model checksum mismatch")
        shared = "assets/shared/"
        for name, marker in (("default.yaml", b"schema_list:"), ("mneko_pinyin.schema.yaml", b"schema_id: mneko_pinyin"),
                             ("mneko_pinyin.dict.yaml", b"name: mneko_pinyin"),
                             ("mneko_hotwords.dict.yaml", b"name: mneko_hotwords"),
                             ("opencc/t2s.json", b"conversion_chain")):
            if marker not in apk.read(shared + name):
                raise ValueError(f"missing or unresolved {name}")
        if b"mneko_hotwords" not in apk.read(shared + "mneko_pinyin.dict.yaml"):
            raise ValueError("mneko_pinyin.dict.yaml does not import mneko_hotwords")
        if config["voice"]["enabled"]:
            with zipfile.ZipFile(io.BytesIO(apk.read("assets/mneko/vosk-model-cn.zip"))) as voice:
                for item in ("am/final.mdl", "conf/model.conf", "graph/HCLr.fst"):
                    if not any(f.filename.endswith(item) and f.file_size for f in voice.infolist()):
                        raise ValueError(f"missing voice data: {item}")
                if voice.testzip():
                    raise ValueError("corrupt voice data")
        if apk.testzip():
            raise ValueError("corrupt APK")
        return abi


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    paths = sorted(args.directory.glob("*.apk"))
    if not paths:
        parser.error("no APK files")
    failed = False
    seen = set()
    for path in paths:
        try:
            abi = check(path)
            if abi in seen:
                raise ValueError(f"duplicate output for {abi}")
            seen.add(abi)
            print(f"OK {path.name} {abi} {hashlib.sha256(path.read_bytes()).hexdigest()}")
        except (KeyError, ValueError, OSError, zipfile.BadZipFile) as exc:
            failed = True
            print(f"FAIL {path.name}: {exc}", file=sys.stderr)
    return int(failed)


if __name__ == "__main__":
    sys.exit(main())

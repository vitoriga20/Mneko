#!/usr/bin/env python3
"""Mneko 硬编码与合规扫描（提示词 §1.4 / §8.3）。

检查项：
1. Mneko 源码中不得出现配置里的 meow_token、颜文字字面量；
2. 关键阈值不得在代码中重复出现；
3. 不得使用 Random（颜文字必须确定性选取）；
4. 纯逻辑类不得 import android.*；
5. AndroidManifest 不得含 INTERNET 权限；
6. 配置文件不得超过 64KB，且颜文字不得含 Emoji；
7. 内置颜文字材料库（assets/mneko/kaomoji）条目数量、长度、Emoji、跨分类重复与清单一致性。
"""

import hashlib
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MNEKO_DIR = ROOT / "app/src/main/java/com/osfans/trime/mneko"
CONFIG_PATH = ROOT / "app/src/main/assets/mneko/mneko_config.json"
LIBRARY_DIR = ROOT / "app/src/main/assets/mneko/kaomoji"
MODEL_MAX_BYTES = 2 * 1024 * 1024
MANIFEST_PATH = ROOT / "app/src/main/AndroidManifest.xml"

ANDROID_ALLOWED = {
    "AndroidCommitSink.kt",
    "MnekoRuntime.kt",
    "MnekoVoiceEngine.kt",
    "MnekoVoiceModel.kt",
    "MnekoVoicePermission.kt",
}
EMOJI_RANGES = [
    (0x1F000, 0x1FAFF),
    (0x2600, 0x27BF),
    (0xFE00, 0xFE0F),
    (0x1F3FB, 0x1F3FF),
]
# 颜文字常用的排版装饰符号，非 Emoji；与 KaomojiRules.DECORATIVE_SYMBOLS、
# materials/kaomoji/tools/collect.py 的 DECORATIVE_SYMBOLS 保持一致。
DECORATIVE_SYMBOLS = set("♡♥★☆✧✦✩✪✿❀♪♫✎✏✓✔✕✖※")

errors = []


def rel(path: Path) -> str:
    return path.relative_to(ROOT).as_posix()


def check_sources(config):
    sources = sorted(MNEKO_DIR.rglob("*.kt"))
    if not sources:
        errors.append("mneko 源码目录为空")
        return
    for path in sources:
        text = path.read_text(encoding="utf-8")
        name = path.name

        if config["meow_token"] in text:
            errors.append(f"{rel(path)}: 出现 meow_token 字面量，必须来自配置")

        for emotion, variants in config["kaomoji"].items():
            for variant in variants:
                if variant and variant in text:
                    errors.append(f"{rel(path)}: 出现 {emotion} 颜文字字面量")

        for key in (
            "terminal_max_chars",
            "max_scan_chars",
            "max_sentence_chars",
            "terminal_fallback_ms",
            "paste_burst_chars",
        ):
            value = str(config[key])
            if len(value) >= 3 and re.search(rf"(?<![0-9A-Za-z_.]){re.escape(value)}(?![0-9A-Za-z_.])", text):
                errors.append(f"{rel(path)}: 重复硬编码阈值 {key}={value}")

        for key in ("kaomoji_min_confidence", "neutral_max_confidence"):
            value = str(config["emotion"][key])
            if re.search(rf"(?<![0-9A-Za-z_.]){re.escape(value)}(?![0-9A-Za-z_.])", text):
                errors.append(f"{rel(path)}: 重复硬编码阈值 emotion.{key}={value}")

        for key, value in (config.get("kaomoji_selection") or {}).items():
            literal = str(value)
            if len(literal) >= 3 and re.search(rf"(?<![0-9A-Za-z_.]){re.escape(literal)}(?![0-9A-Za-z_.])", text):
                errors.append(f"{rel(path)}: 重复硬编码阈值 kaomoji_selection.{key}={literal}")

        if re.search(r"\bjava\.util\.Random\b|\bRandom\(", text):
            errors.append(f"{rel(path)}: 不得自行构造随机源，随机只能经 KaomojiSelector 注入")

        if "kotlin.random" in text and name != "KaomojiSelector.kt":
            errors.append(f"{rel(path)}: 随机数只允许 KaomojiSelector 经注入的随机源使用")

        if name not in ANDROID_ALLOWED and re.search(r"^import android\.", text, re.M):
            errors.append(f"{rel(path)}: 纯逻辑类不得依赖 Android framework")


def check_manifest():
    text = MANIFEST_PATH.read_text(encoding="utf-8")
    if "android.permission.INTERNET" in text:
        errors.append("AndroidManifest.xml: 出现 INTERNET 权限")


def check_kaomoji_library(config):
    """材料库：清单与文件一致、条目长度/Emoji/重复、源码中不得写死条目。"""
    index_path = LIBRARY_DIR / "index.json"
    if not index_path.exists():
        errors.append("kaomoji 材料库缺少 index.json")
        return
    try:
        index = json.loads(index_path.read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001
        errors.append(f"kaomoji 材料库 index.json 无法解析: {exc}")
        return

    max_codepoints = index.get("max_codepoints")
    if not isinstance(max_codepoints, int) or max_codepoints <= 0:
        errors.append("kaomoji 材料库缺少合法 max_codepoints")
        return

    allowed_emotions = set(config["kaomoji"].keys())
    seen = {}
    total = 0
    for category in index.get("taxonomy") or []:
        app_emotion = category.get("app_emotion")
        fine_id = category.get("id")
        if app_emotion not in allowed_emotions:
            errors.append(f"kaomoji 材料库映射到未知情绪: {app_emotion}")
        if fine_id and fine_id not in allowed_emotions:
            errors.append(f"kaomoji 材料库细分类未知: {fine_id}")
        path = LIBRARY_DIR / str(category.get("file") or "")
        if not path.exists():
            errors.append(f"kaomoji 材料库缺少文件: {category.get('file')}")
            continue
        try:
            items = json.loads(path.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001
            errors.append(f"kaomoji 材料库无法解析 {path.name}: {exc}")
            continue
        if len(items) != category.get("count"):
            errors.append(f"kaomoji 材料库计数不符: {path.name}")
        for item in items:
            total += 1
            if len(item) > max_codepoints:
                errors.append(f"{path.name}: 条目超过 {max_codepoints} 码点")
            if "\n" in item or "\t" in item:
                errors.append(f"{path.name}: 条目含控制字符")
            for ch in item:
                if ch in DECORATIVE_SYMBOLS:
                    continue
                cp = ord(ch)
                if any(lo <= cp <= hi for lo, hi in EMOJI_RANGES):
                    errors.append(f"{path.name}: 含 Emoji 码点 U+{cp:04X}")
                    break
            if item in seen:
                errors.append(f"{path.name}: 与 {seen[item]} 重复")
            seen[item] = path.name
    if index.get("total") != total:
        errors.append(f"kaomoji 材料库 total 不符: {index.get('total')} != {total}")

    literals = set()
    for path in sorted(MNEKO_DIR.rglob("*.kt")):
        literals.update(re.findall(r'"([^"\\\n]{2,40})"', path.read_text(encoding="utf-8")))
    for hit in sorted(literals & seen.keys()):
        errors.append(f"mneko 源码写死了材料库条目: {hit}")


def check_config(config):
    size = CONFIG_PATH.stat().st_size
    if size > 64 * 1024:
        errors.append(f"mneko_config.json: 超过 64KB（{size} bytes）")

    selection = config.get("kaomoji_selection") or {}
    avoid = selection.get("avoid_recent")
    weight = selection.get("curated_weight")
    if not isinstance(avoid, int) or isinstance(avoid, bool) or avoid < 0:
        errors.append("kaomoji_selection.avoid_recent 必须是非负整数")
    if not isinstance(weight, (int, float)) or isinstance(weight, bool) or not 0 <= weight <= 1:
        errors.append("kaomoji_selection.curated_weight 必须在 0..1")

    for emotion, variants in config["kaomoji"].items():
        seen = set()
        for variant in variants:
            if variant in seen:
                errors.append(f"kaomoji.{emotion}: 重复条目")
            seen.add(variant)
            if len(variant.encode("utf-32-le")) // 4 > 16:
                errors.append(f"kaomoji.{emotion}: 条目超过 16 个码点")
            for ch in variant:
                if ch in DECORATIVE_SYMBOLS:
                    continue
                cp = ord(ch)
                if any(lo <= cp <= hi for lo, hi in EMOJI_RANGES):
                    errors.append(f"kaomoji.{emotion}: 含 Emoji 码点 U+{cp:04X}")


def check_model(config):
    model = (config.get("emotion") or {}).get("model")
    if not model or not model.get("enabled"):
        return
    asset = model.get("asset") or ""
    path = ROOT / "app/src/main/assets" / asset
    if not path.is_file():
        errors.append(f"情绪模型资产缺失: {asset}")
        return
    size = path.stat().st_size
    if size > MODEL_MAX_BYTES:
        errors.append(f"情绪模型超过 2MB（{size} bytes）")
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    if digest != model.get("sha256"):
        errors.append("情绪模型 sha256 与配置不一致")
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001
        errors.append(f"情绪模型无法解析: {exc}")
        return
    if payload.get("schema") != 1:
        errors.append("情绪模型 schema 非 1")
    labels = payload.get("labels") or []
    if len(labels) != len(set(labels)) or not labels:
        errors.append("情绪模型 labels 为空或重复")
    if len(payload.get("bias") or []) != len(labels):
        errors.append("情绪模型 bias 维度不符")
    if len(payload.get("weights") or []) != len(labels):
        errors.append("情绪模型 weights 维度不符")
    if len(payload.get("grams") or []) != len(payload.get("idf") or []):
        errors.append("情绪模型 grams/idf 维度不符")


def main() -> int:
    try:
        config = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001
        print(f"无法读取配置: {exc}")
        return 1

    check_sources(config)
    check_manifest()
    check_config(config)
    check_kaomoji_library(config)
    check_model(config)

    if errors:
        print("Mneko 扫描发现问题：")
        for item in errors:
            print(f" - {item}")
        return 1
    print("Mneko 扫描通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""根据已构建的 APK 生成 update.json（供 APP 在线更新使用）。

用法：
    python tools/gen_update.py                       # 默认取最新的 release APK
    python tools/gen_update.py --apk <path>          # 指定 APK
    python tools/gen_update.py --changelog "..."     # 自定义更新日志
    python tools/gen_update.py --force               # 强制更新

规则：
- APK 命名 youquys-release-<versionName>.apk
- 线上路径 https://apps.91nb.lol/app/youquys-release-<versionName>.apk
- versionCode 从 APK 的 build.gradle.kts 读取（与包一致）
"""
import argparse
import hashlib
import json
import os
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
APK_DIR = ROOT / "app" / "build" / "outputs" / "apk" / "release"
OUT_JSON = ROOT.parent / "outputs" / "update.json"
BASE_URL = "https://apps.91nb.lol/app"


def read_version():
    gradle = ROOT / "app" / "build.gradle.kts"
    text = gradle.read_text(encoding="utf-8")
    code = re.search(r"versionCode\s*=\s*(\d+)", text)
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    if name is None:
        # versionName 可能引用顶层变量：val appVersionName = "x.y.z"
        ref = re.search(r"versionName\s*=\s*(\w+)", text)
        if ref:
            decl = re.search(rf'val\s+{ref.group(1)}\s*=\s*"([^"]+)"', text)
            if decl:
                name = decl
    if not code or not name:
        sys.exit("无法从 app/build.gradle.kts 读取 versionCode / versionName")
    return int(code.group(1)), name.group(1)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", default=None, help="APK 路径，默认取 release 目录下最新的")
    ap.add_argument("--changelog", default=None, help="更新日志，多行用 \\n 分隔")
    ap.add_argument("--force", action="store_true", help="是否强制更新")
    args = ap.parse_args()

    if args.apk:
        apk = pathlib.Path(args.apk)
    else:
        apks = sorted(APK_DIR.glob("*.apk"), key=lambda p: p.stat().st_mtime, reverse=True)
        if not apks:
            sys.exit(f"未找到 APK，请先构建：{APK_DIR}")
        apk = apks[0]

    version_code, version_name = read_version()
    data = apk.read_bytes()
    size = len(data)
    md5 = hashlib.md5(data).hexdigest()

    changelog = args.changelog or f"版本 {version_name} 更新"
    changelog = changelog.replace("\\n", "\n")

    payload = {
        "versionCode": version_code,
        "versionName": version_name,
        "apkUrl": f"{BASE_URL}/{apk.name}",
        "size": size,
        "changelog": changelog,
        "force": args.force,
        "md5": md5,
    }

    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"APK      : {apk.name}")
    print(f"size     : {size} ({size / 1024 / 1024:.2f} MB)")
    print(f"md5      : {md5}")
    print(f"apkUrl   : {payload['apkUrl']}")
    print(f"已写入   : {OUT_JSON}")


if __name__ == "__main__":
    main()

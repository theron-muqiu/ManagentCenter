#!/usr/bin/env python3
"""日期版本（CalVer: YYYY.M.D[-N]）统一读写与一致性校验工具。"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION_FILE = ROOT / "VERSION"
POM_FILE = ROOT / "backend" / "pom.xml"
PKG_FILE = ROOT / "frontend" / "package.json"
ENV_EXAMPLE_FILE = ROOT / "deploy" / ".env.example"

CALVER_RE = re.compile(r"^\d{4}\.(?:[1-9]|1[0-2])\.(?:[1-9]|[12]\d|3[01])(?:-[1-9]\d*)?$")
POM_VERSION_RE = re.compile(
    r"(<artifactId>managent-center</artifactId>\s*<version>)([^<]+)(</version>)",
    re.MULTILINE,
)


def read_pom_version() -> str:
    text = POM_FILE.read_text(encoding="utf-8")
    m = POM_VERSION_RE.search(text)
    if not m:
        raise RuntimeError(f"未在 {POM_FILE} 中找到 managent-center 版本节点")
    return m.group(2).strip()


def read_pkg_version() -> str:
    data = json.loads(PKG_FILE.read_text(encoding="utf-8"))
    return str(data["version"]).strip()


def read_root_version() -> str:
    return VERSION_FILE.read_text(encoding="utf-8").strip()


def next_today_version(current: str) -> str:
    now = dt.date.today()
    base = f"{now.year}.{now.month}.{now.day}"
    if current == base:
        return f"{base}-2"
    if current.startswith(f"{base}-"):
        suffix = current[len(base) + 1 :]
        if suffix.isdigit():
            return f"{base}-{int(suffix) + 1}"
    return base


def check_versions() -> int:
    root_ver = read_root_version()
    pom_ver = read_pom_version()
    pkg_ver = read_pkg_version()

    errors: list[str] = []
    if not CALVER_RE.match(root_ver):
        errors.append(f"VERSION 格式不合法（应为 YYYY.M.D 或 YYYY.M.D-N）: {root_ver!r}")
    if pom_ver != root_ver:
        errors.append(f"backend/pom.xml 版本不一致: {pom_ver!r} != {root_ver!r}")
    if pkg_ver != root_ver:
        errors.append(f"frontend/package.json 版本不一致: {pkg_ver!r} != {root_ver!r}")

    if errors:
        for err in errors:
            print(f"[ERROR] {err}", file=sys.stderr)
        return 1

    print(f"[OK] 项目版本一致: v{root_ver}")
    return 0


def update_versions(target: str) -> None:
    if not CALVER_RE.match(target):
        raise ValueError(f"版本号 {target!r} 不符合日期版本格式 YYYY.M.D 或 YYYY.M.D-N（不可带前导零）")

    VERSION_FILE.write_text(f"{target}\n", encoding="utf-8")

    pom_text = POM_FILE.read_text(encoding="utf-8")
    new_pom, count = POM_VERSION_RE.subn(rf"\g<1>{target}\g<3>", pom_text, count=1)
    if count != 1:
        raise RuntimeError(f"更新 {POM_FILE} 版本失败")
    POM_FILE.write_text(new_pom, encoding="utf-8")

    pkg_data = json.loads(PKG_FILE.read_text(encoding="utf-8"))
    pkg_data["version"] = target
    PKG_FILE.write_text(json.dumps(pkg_data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    if ENV_EXAMPLE_FILE.exists():
        env_text = ENV_EXAMPLE_FILE.read_text(encoding="utf-8")
        if re.search(r"^APP_VERSION=", env_text, re.MULTILINE):
            # 模板保留默认 local，仅在需要时提示用户手动指定发版标签
            pass

    print(f"[OK] 已更新项目版本为 v{target}（VERSION / backend/pom.xml / frontend/package.json）")


def main() -> int:
    parser = argparse.ArgumentParser(description="ManagentCenter 日期版本管理工具")
    parser.add_argument("version", nargs="?", help="目标版本号（如 2026.12.8 或 2026.12.8-2）")
    parser.add_argument("--today", action="store_true", help="按当前日期生成或递增同日版本号")
    parser.add_argument("--check", action="store_true", help="校验各处版本号是否一致")
    args = parser.parse_args()

    if args.check:
        return check_versions()

    if args.today:
        current = read_root_version() if VERSION_FILE.exists() else ""
        target = next_today_version(current)
    elif args.version:
        target = args.version.strip().lstrip("v")
    else:
        parser.print_help()
        return 2

    update_versions(target)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

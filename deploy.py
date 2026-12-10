#!/usr/bin/env python3
#
# Copyright (c) 2026 tangka
# SPDX-License-Identifier: MIT
#

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

from devkit import require_gitea_server_configured, run_mvn, setup_logging

setup_logging("deploy")

MAVEN_CONFIG_FILE: Path = Path(".mvn/maven.config")
_REVISION_LINE: re.Pattern[str] = re.compile(r"^-Drevision=(\S+)$")
_VERSION_SEMVER: re.Pattern[str] = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")

def read_current_version() -> str:

    if not MAVEN_CONFIG_FILE.is_file():
        sys.exit(f"✗ {MAVEN_CONFIG_FILE} 不存在——先运行 ./build.py 构建")
    with open(MAVEN_CONFIG_FILE, encoding="utf-8") as f:
        hits: list[str] = [m.group(1) for line in f if (m := _REVISION_LINE.match(line.strip()))]
    if len(hits) != 1:
        sys.exit(f"✗ {MAVEN_CONFIG_FILE} 应有且仅有一行 -Drevision=<版本>，实际 {len(hits)} 行")
    return hits[0]

def write_version(version: str) -> None:

    current: str = read_current_version()
    new_content: str = MAVEN_CONFIG_FILE.read_text(encoding="utf-8").replace(
        f"-Drevision={current}", f"-Drevision={version}"
    )
    MAVEN_CONFIG_FILE.write_text(new_content, encoding="utf-8")

def compute_next_version(current: str) -> str:

    m: re.Match[str] | None = _VERSION_SEMVER.match(current)
    if m is None:
        sys.exit(
            f"✗ 当前版本 {current!r} 不是 X.Y.Z 形态（段数不足/非数字）。"
            "minor/major 跳版请先把 maven.config 手动改成目标版本（如 0.2.0）"
        )
    major, minor, patch = int(m.group(1)), int(m.group(2)), int(m.group(3))
    return f"{major}.{minor}.{patch + 1}"

def require_clean_worktree() -> None:

    result: subprocess.CompletedProcess[str] = subprocess.run(
        ["git", "status", "--porcelain"], capture_output=True, text=True
    )
    if result.returncode != 0:
        sys.exit(f"✗ 无法读取 git 状态: {result.stderr.strip()}")
    if result.stdout.strip():
        sys.exit(
            "✗ 工作区有未提交改动——deploy.py 会产生 release commit，要求工作区干净：\n"
            + result.stdout
            + "请先 commit 或 stash 后重跑"
        )

def commit_version(message: str) -> None:

    subprocess.run(["git", "add", str(MAVEN_CONFIG_FILE)], check=True)
    result: subprocess.CompletedProcess[str] = subprocess.run(
        ["git", "commit", "-m", message], capture_output=True, text=True
    )
    if result.returncode != 0:
        sys.exit(f"✗ git commit 失败：{result.stderr}")

def main() -> int:
    parser: argparse.ArgumentParser = argparse.ArgumentParser(
        description="wxcount-java release 发布（版本递增 + commit + mvn clean deploy）"
    )
    parser.add_argument("--dry-run", action="store_true", help="只打印版本计划，不改文件/不 deploy/不 commit")
    args, mvn_args = parser.parse_known_args()

    require_gitea_server_configured()
    require_clean_worktree()
    current: str = read_current_version()
    next_version: str = compute_next_version(current)
    print(f"[deploy] 版本计划: 发布 {current} → 下一版本 {next_version}")

    if args.dry_run:
        print(f"[dry-run] 动作序列:")
        print(f"  1. mvn clean deploy {' '.join(mvn_args) or '(无额外参数)'}")
        print(f"  2. git commit 'chore(release): v{current} → bump to {next_version}'")
        return 0

    rc: int = run_mvn("clean", ["deploy", "-DskipTests"] + mvn_args)
    if rc != 0:
        print(f"[deploy] ✗ deploy 失败（rc={rc}）")
        print(
            f"[deploy] 若失败原因是 gitea 报同名同版本已存在（远程冲突）——"
            f"说明他人已发布 {current}，请手动递增 maven.config 版本后重跑（不自动递增）"
        )
        return rc

    write_version(next_version)
    commit_version(f"chore(release): v{current} → bump to {next_version}")

    print(f"[deploy] ✓ 已发布 {current}，仓内版本现为 {next_version}")
    print(f"[deploy] release commit 已落地（未 push）——确认后请手动 git push")
    return 0

if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
#
# Copyright (c) 2026 tangka
# SPDX-License-Identifier: MIT
#

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

from devkit import require_gitea_server_configured, run_mvn, setup_logging

setup_logging("deploy")

MAVEN_CONFIG_FILE: Path = Path(".mvn/maven.config")
GIT_REQUIRED_FILES: list[str] = ["pom.xml", ".mvn/maven.config"]

def read_current_version() -> str:

    if not MAVEN_CONFIG_FILE.is_file():
        sys.exit(f"✗ {MAVEN_CONFIG_FILE} 不存在——先运行 ./build.py 构建")
    content: str = MAVEN_CONFIG_FILE.read_text(encoding="utf-8")
    match = re.search(r"-Drevision=([^\s]+)", content)
    if not match:
        sys.exit(f"✗ {MAVEN_CONFIG_FILE} 缺少 -Drevision= 行")
    version: str = match.group(1)
    if not version.endswith("-SNAPSHOT"):
        sys.exit(f"✗ 当前版本 {version} 不是 SNAPSHOT——可能处于 release 中间态或格式错误")
    return version

def write_version(version: str) -> None:

    current: str = read_current_version()
    new_content: str = MAVEN_CONFIG_FILE.read_text(encoding="utf-8").replace(
        f"-Drevision={current}", f"-Drevision={version}"
    )
    MAVEN_CONFIG_FILE.write_text(new_content, encoding="utf-8")

def compute_versions(current: str) -> tuple[str, str]:

    stripped: str = current[: -len("-SNAPSHOT")]
    parts: list[str] = stripped.split(".")
    if len(parts) != 3 or not all(p.isdigit() for p in parts):
        sys.exit(f"✗ 版本格式错误：{current}（期望 X.Y.Z-SNAPSHOT）")
    major, minor, patch = parts
    release: str = f"{major}.{minor}.{patch}"
    next_patch: int = int(patch) + 1
    next_dev: str = f"{major}.{minor}.{next_patch}-SNAPSHOT"
    return release, next_dev

def require_clean_worktree() -> None:

    import subprocess
    result = subprocess.run(["git", "status", "--porcelain"], capture_output=True, text=True)
    if result.stdout.strip():
        sys.exit(
            f"✗ 工作区有未提交改动，脚本无法安全 commit：\n{result.stdout}\n"
            f"请先 commit 或 stash 这些改动后再跑 deploy.py"
        )

def commit_version(message: str) -> None:

    import subprocess
    subprocess.run(["git", "add", ".mvn/maven.config"], check=True)
    result = subprocess.run(["git", "commit", "-m", message], capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit(f"✗ git commit 失败：{result.stderr}")

def main() -> int:
    parser = argparse.ArgumentParser(description="wxcount-java release 发布（版本递增 + 两 commit + mvn deploy）")
    parser.add_argument("--dry-run", action="store_true", help="只打印版本计划，不改文件/不 deploy/不 commit")
    args, mvn_args = parser.parse_known_args()

    require_gitea_server_configured()
    require_clean_worktree()

    current: str = read_current_version()
    release, next_dev = compute_versions(current)

    if args.dry_run:
        print(f"[dry-run] 当前版本: {current}")
        print(f"[dry-run] release 版本: {release}")
        print(f"[dry-run] next-dev 版本: {next_dev}")
        print(f"[dry-run] 动作序列:")
        print(f"  1. 改写 .mvn/maven.config → -Drevision={release}")
        print(f"  2. mvn deploy")
        print(f"  3. git commit 'chore(release): v{release}'")
        print(f"  4. 改写 .mvn/maven.config → -Drevision={next_dev}")
        print(f"  5. git commit 'chore(release): bump to {next_dev}'")
        return 0

    write_version(release)

    rc: int = run_mvn("clean", ["deploy", "-DskipTests"] + mvn_args)
    if rc != 0:
        write_version(current)
        sys.exit(rc)

    commit_version(f"chore(release): v{release}")
    write_version(next_dev)
    commit_version(f"chore(release): bump to {next_dev}")

    print(f"✓ 发布完成：v{release}")
    print(f"✓ 已 bump 到 {next_dev}")
    print(f"提示：两个 commit 未 push，请手动 git push")
    return 0

if __name__ == "__main__":
    sys.exit(main())

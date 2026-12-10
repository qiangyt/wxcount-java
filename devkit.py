from __future__ import annotations

import os
import shutil
import subprocess
import sys

REPO_DIR: str = os.path.dirname(os.path.abspath(__file__))
ENV_FILE: str = os.path.join(REPO_DIR, ".env")
ENV_LOCAL_FILE: str = os.path.join(REPO_DIR, ".env.local")
TOKEN_KEY: str = "GITEA_DEPLOY_TOKEN"

def read_env_file(path: str) -> dict[str, str]:

    values: dict[str, str] = {}
    if not os.path.isfile(path):
        return values
    with open(path, encoding="utf-8") as f:
        for line in f:
            stripped: str = line.strip()
            if not stripped or stripped.startswith("#") or "=" not in stripped:
                continue
            key, value = stripped.split("=", 1)
            values[key.strip()] = value.strip().strip("'\"")
    return values

def apply_env() -> None:

    env_defaults: dict[str, str] = read_env_file(ENV_FILE)
    if TOKEN_KEY in env_defaults:
        print(
            f"[devkit] ✗ {TOKEN_KEY} 出现在 .env（入 git 文件）——密钥禁止入库，"
            "请移到 .env.local（gitignored；模板见 .env.local.example）。",
            file=sys.stderr,
        )
        sys.exit(1)
    merged: dict[str, str] = {**env_defaults, **read_env_file(ENV_LOCAL_FILE)}
    for key, value in merged.items():
        os.environ.setdefault(key, value)

def mvnd_daemon_running() -> bool:

    try:
        result: subprocess.CompletedProcess[str] = subprocess.run(
            ["pgrep", "-f", "MavenDaemon"],
            capture_output=True,
            text=True,
            timeout=5,
        )
    except (FileNotFoundError, subprocess.TimeoutExpired):
        return False
    return result.returncode == 0

def mvn_cmd() -> list[str]:

    use_mvnd: bool = os.environ.get("TANGKA_MVND", "").lower() not in ("false", "0")
    if use_mvnd and shutil.which("mvnd"):
        return ["mvnd"]
    return ["mvn"]

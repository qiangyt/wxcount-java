from __future__ import annotations

import logging
import os
import shutil
import subprocess
import sys

from dotenv import dotenv_values

REPO_DIR: str = os.path.dirname(os.path.abspath(__file__))
ENV_FILE: str = os.path.join(REPO_DIR, ".env")
ENV_LOCAL_FILE: str = os.path.join(REPO_DIR, ".env.local")
TOKEN_KEY: str = "GITEA_DEPLOY_TOKEN"

log: logging.Logger = logging.getLogger("wxcount-java")

def setup_logging(script_name: str) -> None:

    print(f"[{script_name}] 日志输出到 {script_name}.log，出错时查看此文件", file=sys.stderr)
    log.setLevel(logging.INFO)

    log.handlers.clear()
    _handler_console = logging.StreamHandler()
    _handler_console.setFormatter(logging.Formatter("%(message)s"))
    log.addHandler(_handler_console)
    _handler_file = logging.FileHandler(
        os.path.join(REPO_DIR, f"{script_name}.log"), encoding="utf-8"
    )
    _handler_file.setFormatter(logging.Formatter("%(asctime)s %(message)s", datefmt="%H:%M:%S"))
    log.addHandler(_handler_file)

def apply_env() -> None:

    env_defaults: dict[str, str | None] = dotenv_values(ENV_FILE)
    if TOKEN_KEY in env_defaults:
        log.error(
            f"✗ {TOKEN_KEY} 出现在 .env（入 git 文件）——密钥禁止入库，"
            "请移到 .env.local（gitignored；模板见 .env.local.example）。"
        )
        sys.exit(1)
    merged: dict[str, str | None] = {**env_defaults, **dotenv_values(ENV_LOCAL_FILE)}
    for key, value in merged.items():
        if value is not None:
            os.environ.setdefault(key, value)

def token_available() -> bool:

    return bool(os.environ.get(TOKEN_KEY))

def require_token() -> None:

    if not token_available():
        sys.exit(
            f"✗ {TOKEN_KEY} 未设置（.env.local 与环境均无）——gitea2 全站需登录，"
            f"匿名操作必 401（2026-08-20 实测）。请 cp .env.local.example .env.local 并填"
            f"{TOKEN_KEY}（可从 code/.env.local 抄同一 token，gitignored 不入库），"
            f"或临时 export {TOKEN_KEY}=... 后重跑。"
        )

def run_mvn(action: str, args: list[str] | None = None, use_daemon: bool = True) -> int:

    cmd: list[str] = (mvn_cmd() if use_daemon else ["mvn"]) + [action] + (args or [])
    log.info("[%s] %s", action, " ".join(cmd))
    return subprocess.run(cmd).returncode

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

    use_mvnd: bool = os.environ.get("USE_MVND", "").lower() not in ("false", "0")
    if use_mvnd and shutil.which("mvnd"):
        return ["mvnd"]
    return ["mvn"]

#
# Copyright (c) 2026 Yiting Qiang
# SPDX-License-Identifier: MIT
#

from __future__ import annotations

import logging
import os
import re
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

from dotenv import dotenv_values

REPO_DIR: str = os.path.dirname(os.path.abspath(__file__))
ENV_FILE: str = os.path.join(REPO_DIR, ".env")
ENV_LOCAL_FILE: str = os.path.join(REPO_DIR, ".env.local")
USER_SETTINGS_FILE: Path = Path.home() / ".m2" / "settings.xml"
SETTINGS_NS: str = "{http://maven.apache.org/SETTINGS/1.2.0}"

log: logging.Logger = logging.getLogger("wxcount-java")

_GITEA_SETUP_HINT: str = (
    "✗ ~/.m2/settings.xml 未配置 gitea server（Authorization 头）——gitea2 全站需登录，匿名 401。\n"
    "一次性配置：在 ~/.m2/settings.xml 的 <servers> 内加入（token 与 code/.env.local 的\n"
    "GITEA_DEPLOY_TOKEN 同值，gitea2 → Settings → Applications 生成，需 packages 写权限）：\n"
    "  <server>\n"
    "    <id>gitea</id>\n"
    "    <configuration>\n"
    "      <httpHeaders>\n"
    "        <property>\n"
    "          <name>Authorization</name>\n"
    "          <value>token <你的 GITEA_DEPLOY_TOKEN></value>\n"
    "        </property>\n"
    "      </httpHeaders>\n"
    "    </configuration>\n"
    "  </server>"
)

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

def load_use_mvnd() -> bool:

    merged: dict[str, str | None] = {**dotenv_values(ENV_FILE)}
    if os.path.isfile(ENV_LOCAL_FILE):
        merged.update(dotenv_values(ENV_LOCAL_FILE))
    value: str | None = os.environ.get("USE_MVND", merged.get("USE_MVND"))
    return value is None or value.strip().lower() not in ("false", "0")

def require_gitea_server_configured() -> None:

    if not USER_SETTINGS_FILE.is_file():
        sys.exit(_GITEA_SETUP_HINT)
    try:
        root: ET.Element = ET.parse(USER_SETTINGS_FILE).getroot()
    except ET.ParseError as exc:
        sys.exit(f"✗ {USER_SETTINGS_FILE} 解析失败：{exc}\n\n{_GITEA_SETUP_HINT}")
    for server in root.iter(f"{SETTINGS_NS}server"):
        id_el: ET.Element | None = server.find(f"{SETTINGS_NS}id")
        if id_el is None or id_el.text != "gitea":
            continue
        for prop in server.iter(f"{SETTINGS_NS}property"):
            name_el: ET.Element | None = prop.find(f"{SETTINGS_NS}name")
            value_el: ET.Element | None = prop.find(f"{SETTINGS_NS}value")
            if (
                name_el is not None
                and name_el.text == "Authorization"
                and value_el is not None
                and value_el.text is not None
                and value_el.text.strip().startswith("token ")
                and len(value_el.text.strip()) > len("token ")
            ):
                return
        sys.exit(
            f"✗ {USER_SETTINGS_FILE} 的 <server id=gitea> 缺少有效的 Authorization 头"
            f"（须为 'token <值>' 且非空）。\n\n{_GITEA_SETUP_HINT}"
        )
    sys.exit(_GITEA_SETUP_HINT)

_ANSI_ESCAPE: re.Pattern[str] = re.compile(r"\x1b\[[0-9;]*m")

def _strip_ansi(text: str) -> str:

    return _ANSI_ESCAPE.sub("", text)

def run_mvn(action: str, args: list[str] | None = None) -> int:

    cmd: list[str] = mvn_cmd() + [action] + (args or [])

    if "--color" not in cmd:
        cmd.append("--color=always")
    log.info("[%s] %s", action, " ".join(cmd))

    log_file: str | None = None
    for handler in log.handlers:
        if isinstance(handler, logging.FileHandler):
            log_file = handler.baseFilename
            break

    process: subprocess.Popen[str] = subprocess.Popen(
        cmd,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    assert process.stdout is not None

    with open(log_file, "a", encoding="utf-8") if log_file else open(os.devnull, "w") as f:
        for line in process.stdout:
            print(line, end="")

            ts: str = time.strftime("%H:%M:%S")
            f.write(f"{ts} {_strip_ansi(line)}")
    return process.wait()

def mvn_cmd() -> list[str]:

    if load_use_mvnd() and shutil.which("mvnd"):
        return ["mvnd"]
    return ["mvn"]

def require_venv(script_path: str) -> None:

    repo_dir: str = os.path.dirname(os.path.abspath(script_path))
    venv_root: str = os.path.join(repo_dir, "venv")
    if not os.path.isdir(venv_root):
        sys.exit(
            "✗ venv/ does not exist. Initialize the venv first (first time only):\n"
            "    python3.11 -m venv venv\n"
            "    venv/bin/pip install -r requirements.txt"
        )
    if not os.path.abspath(sys.executable).startswith(venv_root + os.sep):
        script_name: str = os.path.basename(script_path)
        sys.exit(
            f"✗ this script must be run with the Python inside this repo's venv/: venv/bin/python {script_name}"
        )

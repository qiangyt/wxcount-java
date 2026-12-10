#!/usr/bin/env python3

from __future__ import annotations

import os
import subprocess
import sys

from build import apply_gitea_token, TOKEN_KEY

def main() -> int:
    token_available: bool = apply_gitea_token()
    if not token_available:
        print(
            f"[deploy.py] ✗ {TOKEN_KEY} 未设置（.env.local 与环境均无）——gitea2 全站需登录，"
            f"匿名 deploy 必 401（2026-08-20 实测）。请 cp .env.local.example .env.local 并填"
            f"{TOKEN_KEY}（可从 code/.env.local 抄同一 token，gitignored 不入库），"
            f"或临时 export {TOKEN_KEY}=... 后重跑。",
            file=sys.stderr,
        )
        return 1
    target: str = os.environ.get("GITEA_MAVEN_URL", "https://gitea2.wxcount.com/api/packages/tangka/maven")
    print(
        f"[deploy.py] token 就绪（环境 export 或 .env.local），"
        f"mvn deploy → {target}（进程内，不经 mvnd daemon）"
    )
    return subprocess.run(["mvn", "deploy"] + sys.argv[1:]).returncode

if __name__ == "__main__":
    sys.exit(main())

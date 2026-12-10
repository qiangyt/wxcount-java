#!/usr/bin/env python3

from __future__ import annotations

import sys

from devkit import apply_env, require_token, run_mvn, setup_logging

setup_logging("deploy")

def main() -> int:
    apply_env()
    require_token()
    return run_mvn("deploy", sys.argv[1:], use_daemon=False)

if __name__ == "__main__":
    sys.exit(main())

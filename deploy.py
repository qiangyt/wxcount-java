#!/usr/bin/env python3

from __future__ import annotations

import sys

from devkit import require_gitea_server_configured, run_mvn, setup_logging

setup_logging("deploy")

def main() -> int:
    require_gitea_server_configured()
    return run_mvn("deploy", sys.argv[1:])

if __name__ == "__main__":
    sys.exit(main())

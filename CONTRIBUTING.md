# Contributing to wxcount-java

Thanks for your interest in improving the wxcount shared Java libraries!

## Reporting issues

- Bug reports and feature requests go through
  [GitHub Issues](https://github.com/qiangyt/wxcount-java/issues). Please use the
  provided templates.
- For security vulnerabilities, do **not** open a public issue — follow
  [SECURITY.md](SECURITY.md).

## Building from source

Prerequisites: JDK 25. The bundled Maven wrapper (`./mvnw`) provides Maven itself;
a local Maven 3.9+ (`mvn`/`mvnd`) works as well.

```bash
git clone https://github.com/qiangyt/wxcount-java.git
cd wxcount-java
./mvnw install
```

The project is a single multi-module Maven reactor. Every commit must keep
`./mvnw install` green — continuous integration runs exactly this build plus the
license header check.

## Modules

- `wxcount-common` — JSON/REST primitives, error model
- `wxcount-common-test` — infra image tag single source for test-scope consumers
- `wxcount-hatchet` — Hatchet workflow SDK + Spring Boot auto-configuration
- `wxcount-framework` — tenant routing, event hub, i18n, web exception handling
- `wxcount-framework-test` — test-scope IT support for framework consumers

Dependency direction: `common` ← `hatchet` ← `framework`.

## Source style

- Files carry the SPDX license header (`Copyright (c) 2026 Yiting Qiang` +
  `SPDX-License-Identifier: MPL-2.0`); `mvn license:check` enforces it.
- Java follows the existing formatting in each module; keep diff noise low.
- Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/)
  (`feat:`, `fix:`, `refactor:`, `docs:`, `chore:` …).

## Pull requests

1. Fork the repository and create a topic branch.
2. Keep the change focused; add or adjust documentation when behavior changes.
3. Make sure `mvn install` passes locally.
4. Open the pull request using the provided template and link the issue it addresses.

## License

By contributing, you agree that your contributions are licensed under the
[Mozilla Public License 2.0](LICENSE).

In addition, all contributions are subject to the [Contributor License Agreement](CLA.md)
(贡献者许可协议，工程草案): you retain copyright, grant the Maintainer the right to
sublicense your contributions (including commercial dual licensing), grant a patent
license, and the Maintainer commits to releasing contributions under the Repository's
existing open-source license. By submitting a pull request you agree to the CLA.

# Security Policy

wxcount-java is a set of shared Java libraries (common REST/JSON primitives, a Hatchet
workflow SDK, and a Spring Boot framework layer). The libraries run inside your
applications, so their security posture largely follows your application's deployment.

## Supported versions

| Version | Supported |
|---|---|
| 0.2.x | yes (first public release line) |
| < 0.2.0 | no (internal pre-release iterations) |

## Reporting a vulnerability

Please do **not** report security vulnerabilities through public GitHub issues.

- Preferred: open a private vulnerability report via
  [GitHub Security Advisories](https://github.com/wxcount/wxcount-java/security/advisories).
- Alternatively, email **qiangyt@wxcount.com** (please use a descriptive subject such as
  "wxcount-java security report").

Include as much of the following as you can: affected version, reproduction steps or
PoC, impact assessment, and any suggested fix. You will get an initial response within
a few days; we will keep you informed as the fix progresses and credit you in the
release notes unless you prefer to stay anonymous.

## Notes for deployers

- Credentials passed to `ApiClient` (Basic/Bearer) are kept in memory only and are
  never logged by the library; you remain responsible for how you store and transmit
  them.
- The Hatchet SDK manages tenant-scoped tokens for your configured Hatchet endpoint;
  run Hatchet on a trusted network and use TLS in front of it.
- Dependency updates are released as patch versions; subscribe to GitHub releases to
  be notified.

## Security update policy

Security fixes are released as patch versions and announced in the release notes of
this repository.

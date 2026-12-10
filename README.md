> [!WARNING]
> **Not ready for public release.** This repository is currently public only to facilitate ongoing engineering work (CI, publishing infrastructure). The project has not been officially released — everything here is subject to change and should not be treated as a published version.

English | [简体中文](README.zh.md)

# wxcount-java

A standalone repo of wxcount shared libraries: a collection of base libraries reused across Java services. Maven groupId `com.wxcount`; the single source of versioning is the `-Drevision` line in `.mvn/maven.config` (all poms declare `${revision}`, resolved by flatten-maven-plugin at install/deploy time).

| Module | Role |
|------|------|
| `wxcount-common` | General-purpose base library: unified exceptions and error codes, an HTTP transport layer (`HttpExchange` / `ApiClient`, with structured remote-error mapping), and common utilities |
| `wxcount-ijsonrpc` | Reverse JSON-RPC over WebSocket (built on `wxcount-common` and Spring WebSocket): the client connects to the server, and the server issues RPCs over that connection and collects results synchronously |
| `wxcount-hatchet` | Hatchet workflow SDK wrapper (high-level API for workflow definition and triggering) |
| `wxcount-framework` | Spring Boot enhancement framework: multi-tenant routing, Flyway wiring, infrastructure clients, the EventHub event surface, Spring AI wiring, and more |
| `wxcount-common-test` | Test infrastructure jar (published as an artifact): shared infra container image constants (`ItInfraImages`) for test classpaths |
| `wxcount-framework-test` | Test infrastructure jar (published as an artifact): IT group base classes and the framework IT host, consumed as a test-scoped dependency |

Dependency direction: `wxcount-common` ← `wxcount-hatchet` ← `wxcount-framework` (and `wxcount-common` ← `wxcount-ijsonrpc`).

## Building from source

Requires JDK 25 and Maven (the repo ships the `mvnw` wrapper):

```bash
mvn install              # compile + package + unit tests
mvn install -DskipTests  # skip tests
```

Integration tests (`src/it/`) rely on an internal test environment and are not published with the public repo; public CI (`.github/workflows/`) runs the unit-test-only build.

## Public Maven Repositories

wxcount-java is published to two Maven repositories (all artifacts are GPG-signed; see `.github/workflows/` for the release pipelines):

- **Everyday versions (GitHub Pages public artifact repo)**: built once per release and published to
  `https://qiangyt.github.io/maven`, the public artifact repo shared by the three products
  wxcount-java / kailash / wxcount-iam (groupId `com.wxcount` for wxcount-java and kailash;
  `com.wxcount.iam` for wxcount-iam). Artifacts appear immediately
  after publishing; the newest version lands here first.
- **Maven Central (periodic versions)**: versions on Central are rebuilt by the Central workflow
  (`release.yml`) **from artifacts already registered on Pages** and uploaded via `upload-central`
  (the upload only counts as done once polling reaches the `VALIDATED`/`PUBLISHED` terminal states;
  under `USER_MANAGED`, after polling reaches `VALIDATED` a human must review the deployment on the
  Central Portal Deployments page and click Publish, or Drop it and re-upload on failure) — triggered
  on demand at intervals, not for every release, and it lands later than Pages. Central is never
  rebuilt from source; artifacts on both repos come from the same build.

### Consumer configuration

Add the repository declaration to your `pom.xml` (or a profile in `settings.xml`) to pull every
public version from Pages:

```xml
<repositories>
    <repository>
        <id>wxcount-maven</id>
        <url>https://qiangyt.github.io/maven</url>
        <releases>
            <enabled>true</enabled>
        </releases>
        <snapshots>
            <enabled>false</enabled>
        </snapshots>
    </repository>
</repositories>
```

Example dependency coordinates:

```xml
<dependency>
    <groupId>com.wxcount</groupId>
    <artifactId>wxcount-framework</artifactId>
    <version>0.5.1</version>
</dependency>
```

Projects that consume only Maven Central need no configuration at all (Central is Maven's default
repository), but the versions available there may lag behind Pages.

### Signature verification

All artifacts are GPG-signed. The release public key is distributed with the artifact repo (the
[`tools/keys/wxcount-release.asc`](https://github.com/qiangyt/maven/blob/master/tools/keys/wxcount-release.asc)
file in the `qiangyt/maven` repo), fingerprint:

```
6C1F74FA8C7688861CFD653FF1D76E039925D973
```

After importing the key, verify each artifact with `gpg --verify <artifact>.asc <artifact>`.

### Dynamic versions

When using Maven dynamic versions (`LATEST` / version ranges — anything resolved via
`maven-metadata.xml`), the Pages repo's version metadata may be stale in your local cache — resolve
with `mvn -U` (`--update-snapshots`) for Maven, or `--refresh-dependencies` for Gradle, to force a
metadata refresh. Consumption pinned to exact
version numbers is unaffected: artifacts are immutable; once published, a GAV directory is never
rewritten.

## License

wxcount-java is released under the **Mozilla Public License 2.0** (MPL 2.0) — an OSI-approved open
source license. Key properties:

- **File-level copyleft**: modified MPL source files must stay open source under MPL 2.0;
  unmodified files and new files may be released under other licenses
- **Larger works may use different terms**: when MPL files are combined with proprietary code into
  a larger work, the whole does not have to be re-licensed under MPL
- **Patent grant**: contributors grant users a patent license, with a defensive termination clause
- **No additional use restrictions**: usable in commercial products and for external services

wxcount-java is the standalone repo of the wxcount shared libraries (wxcount-common +
wxcount-hatchet + wxcount-framework; dependency direction common ← hatchet ← framework).

See [LICENSE](LICENSE) for the full terms (the English text is authoritative).

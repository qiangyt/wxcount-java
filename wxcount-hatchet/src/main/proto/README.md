# Hatchet proto (vendored)

The `api-contracts/` subdirectory in this directory is a copy of the proto definitions for **Hatchet engine v0.105.16**.

## Source

| Field | Value |
|---|---|
| Upstream repository | `hatchet-dev/hatchet` |
| Tag | `v0.105.16` |
| Source URL (tree) | https://github.com/hatchet-dev/hatchet/tree/v0.105.16/api-contracts |
| Pull date | 2026-09-07 |
| Aligned engine image | `hatchet-lite:v0.105.16@sha256:e450739e...` (the image tag is held by the `HATCHET_IMAGE` key in the repository root `.env` and consumed by the kailash hatchet plugin IT fixture `SharedHatchetContainer` in kailash-plugin-hatchet-driver src/it; the proto version and the engine tag must be kept in sync manually) |

## Why vendored

Hatchet has **no official Java SDK** (Python/TypeScript/Go only), so Java integration means `protoc`-generated stubs plus a hand-written worker protocol.
The proto files are a stable contract, and pinning the version prevents drift; once vendored, the build no longer pulls from the upstream repository at runtime.

## Physical directory layout

```
api-contracts/
├── dispatcher/dispatcher.proto     # service Dispatcher (worker registration / streaming tasks / heartbeat)
├── events/events.proto             # service EventsService (event pub/sub)
├── v1/
│   ├── dispatcher.proto            # service V1Dispatcher (v1 protocol)
│   ├── workflows.proto             # service AdminService (admin API)
│   └── shared/
│       ├── condition.proto         # trigger condition message (cron / event / webhook)
│       └── trigger.proto           # trigger message
└── workflows/workflows.proto       # service WorkflowService (workflow CRUD)
```

There are 7 `.proto` files in total. The proto files reference each other through relative paths (for example `import "v1/shared/condition.proto";`),
so the `<sourceDirectories>` of `protobuf-maven-plugin` must point at `api-contracts/` to let the protoc root
resolve relative imports.

## Java package mapping

The vendored proto files explicitly declare `option java_package` / `option java_outer_classname` / `option java_multiple_files=false` (**the only deviation from the upstream proto allowed in this repository**; see "Upstream deviation" below for the reason). All generated Java stubs live under the `com.hatchet.*` packages, so business code can `import` them directly:

| proto | `java_package` | outer class |
|---|---|---|
| `dispatcher/dispatcher.proto` | `com.hatchet.dispatcher` | `DispatcherProto` |
| `events/events.proto` | `com.hatchet.events` | `EventsProto` |
| `workflows/workflows.proto` | `com.hatchet.workflows` | `WorkflowsProto` |
| `v1/dispatcher.proto` | `com.hatchet.v1.dispatcher` | `V1DispatcherProto` |
| `v1/workflows.proto` | `com.hatchet.v1.workflows` | `V1WorkflowsProto` |
| `v1/shared/condition.proto` | `com.hatchet.v1.shared.condition` | `ConditionProto` |
| `v1/shared/trigger.proto` | `com.hatchet.v1.shared.trigger` | `TriggerProto` |

`service Foo` generates `FooGrpc` (same package), and messages live inside the outer class (for example `DispatcherProto.WorkerRegisterRequest`).

## Upstream deviation

The upstream proto files do not declare `java_package`, which puts the generated classes into the Java default package (`<unnamed>`) where they cannot be `import`ed, leaving business code with reflection as the only way to reach them.
This repository instead adds 3 lines of `option java_*` to every proto file:

- **Does not change the wire protocol** (the option only affects Java code generation; the serialized bytes are identical to upstream)
- **Does not affect the other language SDKs** (the Go `go_package` / Python `python_package` options stay unchanged)
- **Strongly typed stubs** (business code imports them directly, with no reflection runtime cost)

These 3 option lines have to be re-added by hand to the new proto files when upgrading (upgrade steps §4).

## Upgrade steps

To upgrade to a new Hatchet version (for example v0.90.x), work through the following order:

1. **Raise the engine image first**: change `HATCHET_IMAGE` in the repository root `.env` to the new tag (consumed by the kailash hatchet plugin IT fixture `SharedHatchetContainer`), then run the kailash IT suite to verify the engine is healthy
2. **Then raise the proto tag**:
   - change the `<hatchet.proto.version>` property in this module's `pom.xml`
   - replace the entire contents of the `api-contracts/` directory (download from https://github.com/hatchet-dev/hatchet/tree/<new-tag>/api-contracts)
   - **re-add `option java_package` / `java_outer_classname` / `java_multiple_files=false` to every proto file** (see the "Java package mapping" table)
   - update the Tag / Source URL / pull date / aligned engine image rows in this README
3. **Regenerate the stubs**: `./build.py -pl wxcount-hatchet clean install` (run from this repository's root)
4. **Run the full regression**: `./build.py clean install` (whole repository, full suite)
5. **Check SDK layer compatibility**: if the new proto adds or removes fields, `HatchetClient` / `WorkflowBuilder` / the Policy translation layer must be updated in step

## Allowed changes to the .proto files

**Allowed only**: adding/updating the three `option java_package` / `option java_outer_classname` / `option java_multiple_files=false` lines (does not break wire compatibility).

**Forbidden**: modifying message / enum / service / field numbers / field types (breaks the wire protocol).

# Hatchet proto（vendored）

本目录下的 `api-contracts/` 子目录是 **Hatchet engine v0.105.16** 的 proto 定义副本。

## 来源

| 字段 | 值 |
|---|---|
| 上游仓库 | `hatchet-dev/hatchet` |
| Tag | `v0.105.16` |
| 来源 URL（tree） | https://github.com/hatchet-dev/hatchet/tree/v0.105.16/api-contracts |
| 拉取日期 | 2026-09-07 |
| 对齐 engine image | `hatchet-lite:v0.105.16@sha256:e450739e...`（镜像 tag 由仓库根 `.env` 的 `HATCHET_IMAGE` 自持，kailash hatchet 插件 IT 设施 `SharedHatchetContainer`（kailash-plugin-hatchet-driver src/it）消费；proto 版本与 engine tag 需人工保持一致） |

## 为什么 vendored

Hatchet **无官方 Java SDK**（仅 Python/TypeScript/Go），Java 集成 = `protoc` 生成 stubs + 手动 worker 协议。
proto 是稳定契约，固定版本防漂移；vendored 后构建不依赖外部仓库运行时拉取。

## 物理目录结构

```
api-contracts/
├── dispatcher/dispatcher.proto     # service Dispatcher（worker 注册 / 流式任务 / 心跳）
├── events/events.proto             # service EventsService（event pub/sub）
├── v1/
│   ├── dispatcher.proto            # service V1Dispatcher（v1 协议）
│   ├── workflows.proto             # service AdminService（admin API）
│   └── shared/
│       ├── condition.proto         # 触发条件消息（cron / event / webhook）
│       └── trigger.proto           # trigger 消息
└── workflows/workflows.proto       # service WorkflowService（workflow CRUD）
```

共 7 个 `.proto` 文件。proto 文件之间用相对路径互引（如 `import "v1/shared/condition.proto";`），
因此 `protobuf-maven-plugin` 的 `<sourceDirectories>` 必须指向 `api-contracts/`，让 protoc 根
能解析相对 import。

## Java 包映射

vendored proto 显式声明 `option java_package` / `option java_outer_classname` / `option java_multiple_files=false`（**本仓库对上游 proto 的唯一允许偏移**，原因见下文「上游偏移说明」）。生成的 Java stub 全部位于 `com.hatchet.*` 包下，业务代码可直接 `import`：

| proto | `java_package` | outer class |
|---|---|---|
| `dispatcher/dispatcher.proto` | `com.hatchet.dispatcher` | `DispatcherProto` |
| `events/events.proto` | `com.hatchet.events` | `EventsProto` |
| `workflows/workflows.proto` | `com.hatchet.workflows` | `WorkflowsProto` |
| `v1/dispatcher.proto` | `com.hatchet.v1.dispatcher` | `V1DispatcherProto` |
| `v1/workflows.proto` | `com.hatchet.v1.workflows` | `V1WorkflowsProto` |
| `v1/shared/condition.proto` | `com.hatchet.v1.shared.condition` | `ConditionProto` |
| `v1/shared/trigger.proto` | `com.hatchet.v1.shared.trigger` | `TriggerProto` |

`service Foo` 生成 `FooGrpc`（同包），message 在 outer class 内（如 `DispatcherProto.WorkerRegisterRequest`）。

## 上游偏移说明

上游 proto 未声明 `java_package`，导致 Java 默认包（`<unnamed>`）的类无法 `import`，业务代码只能反射访问。
本仓库选择为每个 proto 添加 3 行 `option java_*`：

- **不改变 wire 协议**（option 只影响 Java 代码生成，序列化字节与上游完全一致）
- **不影响其他语言 SDK**（Go `go_package` / Python `python_package` 不变）
- **强类型 stubs**（业务代码直接 import，无反射运行时开销）

升级时需在新版 proto 上手动重加这 3 行 option（升级步骤 §4）。

## 升级步骤

升级到新 Hatchet 版本（如 v0.90.x）时按以下顺序操作：

1. **先升 engine image**：改仓库根 `.env` 的 `HATCHET_IMAGE` 到新 tag（kailash hatchet 插件 IT 设施 `SharedHatchetContainer` 消费），跑 kailash IT 验证 engine 正常
2. **再升 proto tag**：
   - 改本模块 `pom.xml` 的 `<hatchet.proto.version>` property
   - 替换 `api-contracts/` 目录全部内容（从 https://github.com/hatchet-dev/hatchet/tree/<new-tag>/api-contracts 下载）
   - **对每个 proto 重加 `option java_package` / `java_outer_classname` / `java_multiple_files=false`**（参见「Java 包映射」表）
   - 更新本 README 的 Tag / 来源 URL / 拉取日期 / 对齐 engine image 行
3. **重生成 stubs**：`./build.py -pl wxcount-hatchet clean install`（本仓根执行）
4. **跑全量回归**：`./build.py clean install`（全仓全量）
5. **检查 SDK 层兼容性**：若新 proto 增删字段，需同步 `HatchetClient` / `WorkflowBuilder` / Policy 翻译层

## 对 .proto 文件的允许修改

**仅允许**：添加/更新 `option java_package` / `option java_outer_classname` / `option java_multiple_files=false` 三行（不改变 wire 兼容性）。

**禁止**：修改 message / enum / service / field 编号 / 字段类型（破坏 wire 协议）。

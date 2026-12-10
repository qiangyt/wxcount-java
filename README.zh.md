> [!WARNING]
> **尚未准备好公开发布。** 本仓当前公开仅为方便实施（CI、发布基础设施等工程工作），项目尚未正式对外发布——内容随时可能变动，请勿视为已发布版本。

[English](README.md) | 简体中文

# wxcount-java

wxcount 共享库独立仓：Java 服务复用的基础库集合，maven groupId `com.wxcount`，版本单一源 = `.mvn/maven.config` 的 `-Drevision`（全部 pom 为 `${revision}`，flatten-maven-plugin 在 install/deploy 时解析）。

| 模块 | 角色 |
|------|------|
| `wxcount-common` | 通用基础库：统一异常与错误码、HTTP 传输层（`HttpExchange` / `ApiClient`，含结构化远程错误映射）、常用工具件 |
| `wxcount-ijsonrpc` | 基于 WebSocket 的反向 JSON-RPC 库（依赖 `wxcount-common` 与 Spring WebSocket）：客户端主动连向服务端，服务端通过该连接发起 RPC 调用并同步收集结果 |
| `wxcount-hatchet` | Hatchet workflow SDK 封装（workflow 定义与触发的高层 API） |
| `wxcount-framework` | Spring Boot 增强框架：多租户路由、Flyway 装配、基础设施客户端、EventHub 事件面、Spring AI 装配等 |
| `wxcount-common-test` | 测试设施 jar（随构件发布）：共享 infra 容器镜像常量（`ItInfraImages`），供测试 classpath 消费 |
| `wxcount-framework-test` | 测试设施 jar（随构件发布）：IT 组基座与 framework IT 宿主，消费方以 test scope 依赖 |

依赖方向：`wxcount-common` ← `wxcount-hatchet` ← `wxcount-framework`（`wxcount-ijsonrpc` 直接依赖 `wxcount-common`）。

## 构建源码

需要 JDK 25 与 Maven（仓内自带 `mvnw` wrapper）：

```bash
mvn install              # 编译 + 打包 + 单元测试
mvn install -DskipTests  # 跳过测试
```

集成测试（`src/it/`）依赖内部测试环境，不随公开仓发布；公开 CI（`.github/workflows/`）只跑单元测试口径。

## 公共 Maven 仓库

wxcount-java 的公开发布走两级 Maven 仓库（构件全部经 GPG 签名，发布流水线见 `.github/workflows/`）：

- **日常版本（GitHub Pages 公共构件仓）**：每个 release 构建一次，发布到 wxcount-java / kailash /
  wxcount-iam 三产品共享的公共构件仓 `https://qiangyt.github.io/maven`（wxcount-java / kailash 的
  groupId 为 `com.wxcount`，wxcount-iam 为 `com.wxcount.iam`）。
  发布即上架，最新版本先到。
- **Maven Central（定期版本）**：Central 上的版本由 Central workflow（`release.yml`）**从 Pages
  已登记的产物**重建 bundle 后经 `upload-central` 上传（上传内部轮询到 `VALIDATED`/`PUBLISHED`
  终态才算上传成功；`USER_MANAGED` 下轮询到 `VALIDATED` 后，还需人工到 Central Portal
  Deployments 页 review 并点 Publish 才真正上架，出问题可 Drop 重传）——按需定期触发，不是每个
  版本都上 Central，且上架晚于 Pages。Central 不从源码重新构建，两仓产物同源。

### 消费者配置

Maven 项目在 `pom.xml`（或 `settings.xml` 的 profile）里加仓库声明，即可拉取 Pages 上的全部公开版本：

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

依赖坐标示例：

```xml
<dependency>
    <groupId>com.wxcount</groupId>
    <artifactId>wxcount-framework</artifactId>
    <version>0.5.1</version>
</dependency>
```

只消费 Maven Central 的项目无须任何配置（Central 是 Maven 缺省仓库），但拿到的版本可能落后于 Pages。

### 签名验证

所有构件经 GPG 签名。发布公钥随构件仓分发（`qiangyt/maven` 仓的
[`tools/keys/wxcount-release.asc`](https://github.com/qiangyt/maven/blob/master/tools/keys/wxcount-release.asc)），
指纹：

```
6C1F74FA8C7688861CFD653FF1D76E039925D973
```

导入公钥后对每个构件校验：`gpg --verify <artifact>.asc <artifact>`。

### 动态版本

使用 Maven 动态版本（`LATEST` / 版本区间等按 `maven-metadata.xml` 解析的写法）时，Pages 仓库的
版本元数据可能被本地缓存滞后——Maven 解析时加 `mvn -U`（`--update-snapshots`），Gradle 则加
`--refresh-dependencies` 强制刷新元数据。
钉死具体版本号的消费不受影响：构件不可变，同 GAV 目录一旦发布即永不改写。

## 许可证

wxcount-java 采用 **Mozilla Public License 2.0**（MPL 2.0）发布——OSI 认证的开源许可证，核心特征：

- **文件级 Copyleft**：被修改的 MPL 源码文件必须以 MPL 2.0 继续开源；未修改的文件与新写的文件可按其他许可证发布
- **更大作品可用不同条款**：MPL 文件与专有代码组合成更大作品时，整体不必改用 MPL
- **专利授权**：贡献者授予用户专利许可，含防御性终止条款
- **无附加使用限制**：可用于商业产品与对外提供服务

wxcount-java 是 wxcount 共享库独立仓（wxcount-common + wxcount-hatchet + wxcount-framework，依赖方向 common ← hatchet ← framework）。

完整条款见 [LICENSE](LICENSE)（英文原文为准）。

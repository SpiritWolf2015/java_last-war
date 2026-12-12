# Design（分批补齐 login / central 单测并启用 check）

## Context

基线（JaCoCo 0.8.16）：

| 模块 | covered / total | ratio | 达 0.80 需补 |
|---|---|---|---|
| balance-server | 2111 / 2596 | 0.8132 | 已达标 |
| login-server | 1202 / 4246 | 0.283 | 2194 |
| central-server | 18936 / 35395 | 0.535 | 9380 |

login 缺口：`AuthService` 680、12 个 0-covered 类 920（sdk/model 3 个、6 个 PlatformConnector、LoginSession / PasswordResetInfo / SdkLoginCheckTask 等）、`PasswordResetHandler` 309、`LoginMessageHandler` 202、`SDKConnector` 196、`RegisterMessageHandler` 190、`TokenValidationHandler` 108。
central 缺口：47 个 0-covered 类 4480（POJO / model / Manager 居多）、`JdbcStatusRepository` 1286、`GuildManager` 950、`CsCfgFanoutService` 845、`BattleManager` 809、`UserStatusService` 779、`InventoryManager` 733、`QuestManager` 732 等。

三份模块 pom 的 `check` execution 当前被中文注释留白（规则文本与 0.80 阈值保留）。

## Goals / Non-Goals

- Goals：两模块 ratio ≥ 0.80；解除 check 留白并验证 `verify` 成功；生产代码零改动；分多批多 commit 连续推进。
- Non-Goals：不重构生产代码、不降 0.80 阈值、不改 wrapper / 插件 / CI workflow、不启用 `spotbugs` / PMD。

## Decisions

### D1 · 分批顺序

按「投入产出 + 依赖复杂度」排：批 1 login 核心（纯内存 AuthService、POJO、SDK connector、handler 占位形态）→ 批 2 central 的 0-covered POJO / model / 值对象 → 批 3 central 的 Manager / Service 中等复杂类 → 批 4 central 的 JDBC / 大业务类与剩余缺口 → 批 5 解除 check 留白、全量回归与容器 smoke。每批单独 `-Dtest=`、单独覆盖率对比、单独本地 commit。

### D2 · 测试构造策略

`src/main/java` 零改动，测试放被测类同包；外部依赖（ServiceDiscovery、JDBC、Netty ctx）用 Mockito mock，值对象用真实对象以带动真实调用链覆盖。占位 handler 只断言不抛异常与消息契约，SHALL NOT 宣称下行协议已验证。新文件 CRLF、中文注释、静态 import 在前（spotless 实际顺序）。

### D3 · check 启用条件

必须三模块同时 ≥0.80 才解除三处注释；`check` 绑定 `verify`，`install` 必经 verify，故启用前 SHALL 用 `verify -Djacoco.haltOnFailure=false` 或最终 `verify` 确认无 `Rule violated`。SHALL NOT 静默降阈值或删规则。

### D4 · 覆盖率计量

每批用 `python` 解析 `*/target/site/jacoco/jacoco.csv` 的 INSTRUCTION_COVERED / MISSED 汇总，记录增量；`check_all.py` 的 spotless / checkstyle / 编码 / 注释语言门禁覆盖新测试文件。

## Risks / Trade-offs

- [central 覆盖量大、类多] → 按 D1 分批，优先 0-covered 与纯逻辑类；复杂 JDBC 类用 mock，SHALL NOT 引入真实数据库。
- [占位 handler 覆盖率提升不等于协议验证] → 在测试注释与证据中显式说明。
- [连续执行多批时中途回归成本] → 每批只跑定向测试 + 模块级 jacoco 报告，最终统一跑全量 verify / 门禁 / 容器 smoke。

## Migration Plan

1. 批 1 login 核心，记录覆盖率并 commit。
2. 批 2~4 central 分批，逐批记录并 commit。
3. 批 5 解除 check 留白，全量回归、勾选 tasks、本地 commit。

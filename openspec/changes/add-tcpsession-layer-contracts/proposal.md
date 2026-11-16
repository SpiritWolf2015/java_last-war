# Proposal

## Why

`scene-global-actor-and-di-migration` 的 8.2d-4a 门禁探针实测（`CommonLayerContractProbeTest` →
`MultipleFailuresError`）确证：`common/handler` 下 5 个 TCP 会话链类
`ServerSession` / `ClientSession` / `VirtualThreadPerClientHandler` /
`VirtualThreadServerFramework` / `MessageHandlerManager` **全部 `declares 0 TcpSession* contracts`**，
而 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2 与 `openspec/architecture-principles.md`
「三套四层契约」要求「每 TCP 连接会话 SHALL 恰好声明一个 `TcpSession*` 契约」。

同时暴露门禁盲区：`CommonLayerContractTest` / `ProcessLayerContractTest` 的
`IMPLEMENTATIONS = 扫描类 ∩ 已声明契约`，只校验「已声明契约的类」是否合规，
**SHALL NOT 发现「应声明而未声明契约」的类** —— 这是 5 个违规长期不使门禁变红的根因。

按用户裁定，这部分从 `scene-global-actor-and-di-migration` 拆出、以 `CommonLayerContractTest`
的 `@Disabled` 待办显式登记（不静默放过），由本 change 单独处理。

## What Changes

- 给 5 个 TCP 会话链类各补恰好一个 `TcpSession*` 空标记契约（层次归属见 design，按职责推定并
  经单向门禁实证调整）
- 启用 `CommonLayerContractTest` 的 `@Disabled` 待办断言（改为正式生效）
- 修复门禁盲区：新增「`common/handler` 下会话链类 SHALL 声明 `TcpSession*` 契约」的静态断言，
  使「应声明未声明」的类也会让门禁变红
- 不改这些类的任何业务行为、不改 C++ 语义、不涉及端口/协议/线格式

## Capabilities

### New Capabilities
- `tcp-session-layer-contract`: TCP 会话链四层契约的声明覆盖、层次归属与门禁盲区拦截

### Modified Capabilities
（无）

## Impact

- 涉及架构约束：ISP（8 个契约保持空标记）、`.codebuddy/rules/BattleSession拆分开发规则.md` 4.2
  （三套契约作用域互斥、依赖单向 controller → service → dao → pojo）、
  `openspec/architecture-principles.md` 检查表第 10 项（三套四层契约）
- 代码落点（全部在 `common` 模块）：
  - `common/src/main/java/.../common/handler/{ServerSession,ClientSession,VirtualThreadPerClientHandler,VirtualThreadServerFramework,MessageHandlerManager}.java`（各加 `implements`）
  - `common/src/test/java/.../common/layer/CommonLayerContractTest.java`（启用断言 + 新增盲区断言）
- 门禁：`CommonLayerContractTest`（common 模块，surefire 会实际执行）
- 本次为纯工程重构（契约标记 + 静态门禁），**不涉及 C++ 语义移植**，
  按 `.codebuddy/rules/移植文档沉淀规则.md` 第 1 节不触发 SceneServerAnalysis 回写
- 不改动 `scene-global-actor-and-di-migration` 的任何文件；该 change 8.2d-3 / 8.2d-4a follow-up
  中「TcpSession* 契约」待办由本 change 承接，其状态更新留到该 change 归档收口时按裁定处理

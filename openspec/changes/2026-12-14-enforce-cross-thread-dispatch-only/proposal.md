# Proposal

## Why

1. 战斗内存在「同线程投递命令消息」的历史形态：入站消息已由
   `BattleMessageGatewayImpl.submitMessage` → `BattleInbox` 收口到每场 battle actor 虚拟线程，
   `BattleActorRuntime.drainOneFrame` 分发后，链路上仍在 `@BattleScope` 内二次调用
   `BattleCommandExecutor.executeInBattle` → `session.submitCommand(...)`。
   `BattleThreadContext.submitCommand`（`:69-87`）判定 `isInBattleThread()` 为真后是**内联执行**，
   既不入队也不跨线程，只是绕一圈做 `userId → BattleService.getUserBattle →
   EnhancedBattleSessionManager.getBattleSession` 全局反查 + 两层适配器包装
   （`ConsumerBattleCommandAdapter` + 具名 `*Action`）。这一段没有必要。
2. 成因是 `2026-11-06-battle-scoped-message-routing` D3 明确留下的未收口项：
   「8 个 AppService 不改成 `@BattleScope`，其自身反查与签名不在本 change 改造范围」。
   跨线程收口后来前移到 `submitMessage`，app service 里这层成了第二次线程边界判定，
   且判定结果恒为「内联」。此前 `2026-11-01-audit-battle-thread-ownership/design.md:5`
   记录的「所有 GC 驱动业务经 `battleCommandExecutor.executeInBattle` 落到 battle 线程」稳态
   已随 handler 全量 `@BattleScope` 化失效。
3. 现有 12 步 CI 门禁没有任何一步管「投递 API 的调用点是否真的跨线程」，
   靠 review 口头约定挡不住同线程投递回潮；需要一条可判定的硬门禁把规则固化。

## What Changes

- 新增 CI 门禁 `scripts/ci/check_cross_thread_dispatch.py` + 只减不增基线
  `scripts/ci/cross_thread_dispatch_allowlist.txt`：扫描 `submitCommand` / `offerCommand` /
  `executeInBattle` 的调用点，只有登记在基线且注明线程归属的**进程级 / 网络线程入口**允许投递，
  其余（`battle/` 战斗级组件内）一律 `VIOLATION`；基线 STALE 销项，SHALL NOT 靠加基线放行新增违规。
  接入 `scripts/ci/check_all.py` 第 13 步，并补语义锁测试与产物注入 / 评审维度执行点。
- 新增 spec `cross-thread-dispatch-only`：命令 / 消息投递 SHALL 只发生在跨线程边界，
  同线程调用 SHALL 直接调用业务方法，SHALL NOT 经命令通道。
- **批 2（本 change 后续子批，本轮不实施）**：收口 5 个进程级 app service
  （`BattleCombatAppService` / `BattleGoodsService` / `BattlePhaseAppService` /
  `BattleRecoveryAppService` / `BattleSpecialActionAppService`），删 `BattleCommandExecutor`、
  约 20 个具名 `*Action` 与 `ConsumerBattleCommandAdapter`，业务逻辑落到 `@BattleScope` 子域 service，
  由编译期 Dagger 图注入实际依赖（窄接口 / 子域服务），**SHALL NOT 注入或传递 `BattleSession` 根对象**。
- **批 2 同源项**：删 `BattleThreadContext.submitCommand` 的内联分支与
  `BattleSession.submitCommand` / `BattleActorRuntime.submitCommand` 两个转发壳，
  只保留纯入队 `offerCommand`；同步改写 `BattleActorRuntimeTest` 与
  `BattleThreadGateNoDuplicationTest` 两处语义锁，以及 `.codebuddy/rules/BattleSession拆分开发规则.md`
  第 5 节收口描述。该两项与五服务收口存在编译耦合（executor 内部正是 `session.submitCommand`），
  SHALL 同批落地，不得单独成批。
- **BREAKING**：本轮（批 1）零运行时行为变更，只新增门禁与文档；批 2 的 API 删除属结构变更，
  随常规停服更新生效，patch 发布前按 `JVM热更友好编码规范.md` 3.2 审查。

## Capabilities

### New Capabilities

- `cross-thread-dispatch-only`: 命令 / 消息投递只允许发生在跨线程边界；同线程调用 SHALL 直接调用
  业务方法，SHALL NOT 经命令通道；投递调用点 SHALL 由静态门禁按「入口白名单 + 只减不增基线」校验。

### Modified Capabilities

（无）

> 与既有 `thread-ownership-no-lock` 互补：后者管「业务运行态不得有并发保护 API」，
> 本 capability 管「投递 API 的调用点是否真的跨线程」，两者判据互不替代。

## Impact

- **代码（本轮批 1）**：仅新增 1 个 CI Python 脚本、1 个基线文件、1 个语义锁测试，
  改动 `check_all.py` / `openspec/config.yaml` / 工作流评审维度；Java 生产源码零改动。
- **门禁**：`check_all.py` 由 12 步变 13 步；新脚本按项目惯例配 `--self-test` 真红与 STALE 销项。
- **架构原则**：A1（线程边界不下沉）、A10（热更友好形态）不触及；本轮不新增 Java 类型。
- **C++ 语义**：**无 C++ 语义变更**。本轮是线程归属门禁与工程化约束，不改任何移植结论。
  按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，不适用「回写对应服务器知识库」，
  SHALL NOT 派 `doc-syncer`；归档说明中注明。

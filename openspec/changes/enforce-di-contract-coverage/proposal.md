# Enforce DI-constructed objects declare one layer contract

## Why

`com.gzc.just.play.last.war.centralserver.battle.BattleManager` 是由编译期 Dagger 图
构造的进程级单例（`CentralProcessSingletonSeed` 持有、`CentralSingletonModule.provideBattleManager`
以 `@Provides @Singleton` 提供），却既没有实现三层作用域契约里的任何接口，又使用了
4 个 `ConcurrentHashMap` 与 1 个 `AtomicLong`。用户追问「为什么 CI 没有检查 DI 构造对象」，
指向一个结构性缺口：

1. 现有 10 个 `*LayerContractTest` 的锚点是「类是否 `implements` 契约」，且规则
   `BattleSession拆分开发规则.md` §4.2 明文「声明契约即自动纳入，SHALL NOT 手工登记」——
   这是有意的**形态校验**，只覆盖「已声明契约」的类，检不出**漏声明**；
2. Dagger 是编译期图，`@Provides` 返回类型 / `@BindsInstance` / Seed 只存在于源码，
   运行时 `Class.forName` 反射拿不到「由图构造」标记，必须静态解析源码；
3. 规则挂的三个强制点是 `openspec/config.yaml` 的 context/rules、
   `.codebuddy/workflows/change-review.js` 的 architecture-principles 维度、
   `.codebuddy/agents/architecture-reviewer.md` 检查表——全是**评审期**注入，
   `scripts/ci/` 6 个脚本 grep「DI 构造 / @Provides / 契约覆盖」零命中；
4. `禁止手写进程级单例.md` 只禁 `getInstance()` 形态，未要求图构造对象声明契约，
   且该规则没有任何 CI 脚本执行点。

用户裁定：以 **DI 构造点** 为锚点补覆盖率门禁，检查图构造对象必须是
「进程级 `Process*` / TCP 会话级 `TcpSession*` / 单场战斗内级 `InBattle*`」
三套契约中某一套的实现类，禁止没有实现的。

## What Changes

- 新增 `scripts/ci/check_di_contract_coverage.py`：静态解析
  `@Provides` 返回类型、`@BindsInstance` 参数、`*Seed` 字段、`@Inject` 构造器四类 DI 构造点；
  装配类 / 第三方 / JDK / 集合 / protobuf 生成类 / 纯接口豁免；三套契约作用域匹配校验；
  增量 ratchet（`origin/main`）+ 存量 allowlist + STALE 销项。
- 接入 `scripts/ci/check_all.py`：由 8 步扩为 9 步，新门禁为 `[4/9]`。
- 新增 `common/.../di/DiContractCoverageContractTest.java`：S1-S6 静态接入与迷你仓库真红。
- `BattleManager` 补 `implements ProcessService`；关闭时序实证后把 4 个
  `ConcurrentHashMap` 降级为 `HashMap`、`AtomicLong roomIdGenerator` 降级为 `long`；
  对应 allowlist 条目销项。
- 生成 `scripts/ci/di_contract_allowlist.txt`：实测 59 条存量未合规构造点，逐条注明类型与理由。
- **另开 change 登记** `wire-central-battlemanager-dependencies`：实证发现
  `MatchmakingService` / 两个 `@MessageHandler` / `BattleReconciliationService` 的
  `battleManager` 字段零注入点、运行日志 `BATTLE_FLOW` / `BATTLE_FINISH` /
  `CreateBattleResponse` 全部 0 命中，建战 / 结算 / 回滚流程从未生效；按
  `移植文档沉淀规则.md` 规则 5 不静默放过，本 change **不激活**这些未验证流程。

## Capabilities

### New Capabilities

- `di-contract-coverage`：DI 构造对象三层契约覆盖率门禁的判据、增量口径与执行点。
- `central-battle-manager-contract`：`BattleManager` 作为进程级 DI 单例的契约声明、
  单线程写入边界与并发容器降级。

### Modified Capabilities

无（主 spec 不改动，两个 capability 均为新增）。

## Impact

- `scripts/ci/`：新增 1 个门禁脚本 + 1 个 allowlist；`check_all.py` 步骤编号 8 → 9。
- `common/src/test`：新增 1 个 `*ContractTest`（自动进入第 9 步 `-Dtest=*ContractTest`）。
- `central-server`：`BattleManager.java` 改 implements 与集合类型，不改变对外方法签名。
- 其余 58 个存量未合规构造点仅登记 allowlist，**不在本轮补齐契约**；门禁对
  相对 `origin/main` 有变更的文件严格阻断，实现「新写代码即合规、存量逐批收缩」。
- 不涉及 C++ 语义移植，按 `移植文档沉淀规则.md` 第 4 节注明「无 C++ 语义变更，
  不同步对应服务器知识库」。

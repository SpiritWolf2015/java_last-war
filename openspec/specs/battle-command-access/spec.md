# battle-command-access Specification

## Purpose

TBD - created by archiving change retire-battle-thread-gate. Update Purpose after archive.

## Requirements

### Requirement: 战斗命令入口 SHALL 由能力域承载者承接

`BattleCommandAccess` SHALL 声明 28 个战斗命令入口，`BattleCommandAccessImpl` SHALL 是唯一实现，
由 `@BattleScope` 编译期图经 `@Inject` 构造器构造、运行期经 `bindDependencies` 注入真实 service，
SHALL NOT 持有 `BattleSession` 根对象。
`BattleSession` SHALL NOT 再声明这 28 个 facade 方法或 `gateHelper` 字段；仅 3 参
`addEffect` 作为测试子类覆写桥接保留（无门禁、无业务算法），承载者单行委托回它。

#### Scenario: 入口迁移与参数校验保持

- **WHEN** 全库扫描 `BattleSession` 与 `BattleCommandAccessImpl`
- **THEN** 28 个命令入口 SHALL 只在承载者出现，根对象 SHALL 零 `gateHelper.` / 零 `guardVoid(`
- **AND THEN** 原 `guardVoid` 的 `shouldSkip` 参数校验 SHALL 逐字保留为 `if (shouldSkip)` 分支
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添门禁或门禁命令类即失败」

### Requirement: 能力域集合 SHALL 扩展到战斗命令域

`BattleCapabilityBundle` SHALL 增 `BattleCommandAccess` 字段并 implements 该接口，
补 28 个单行委托；`@BattleScope` 编译期图 SHALL 早构造承载者并在 `BattleCapabilityBundle` 构造前注入。
跨线程 SHALL 只经并发队列投递命令，SHALL NOT 恢复门禁投递。

#### Scenario: 装配期注入

- **WHEN** `@BattleScope` 图构造 `BattleCapabilityBundle`
- **THEN** 第 16 个实参 SHALL 是早构造的 `BattleCommandAccessImpl` 实例
- **AND THEN** `BattleCapabilityBundle` SHALL 同步覆盖新接口方法（测试夹具 `TestCapabilitySource` / `TestBundles` 已退场）
- **AND THEN** 承载者 SHALL 属 in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程，
  SHALL NOT 引入锁 / volatile / Atomic* / 并发容器

### Requirement: 门禁死代码 SHALL 退场

33 个门禁 `*Command` 类、`BattleThreadGateHelper` 与 4 个门禁辅助类 SHALL 被删除；
`BattleCommand` 基类、`FinishBattleCommand` / `StopInBattleThreadCommand` 与
`BattleThreadContext` / `BattleActorRuntime` 的 actor 命令通道 SHALL 保留。`.codebuddy/rules/BattleSession拆分开发规则.md` 第 5 节与 2 个 agent 检查表
SHALL 同步修订，SHALL NOT 留下「所有 battle 写操作必须由 BattleSession 线程门禁收口」的旧口径。

#### Scenario: 回归与门禁兜底

- **WHEN** 门禁与命令类删除后跑全量回归
- **THEN** `mvn -pl scene-server test`（1282 用例）与 8 模块 `mvn test` SHALL 全绿
- **AND THEN** `python scripts/ci/check_all.py` 12 步 SHALL 通过
- **AND THEN** 协议字段 / 线格式 / 战斗数值 / C++ 对齐结论 SHALL 逐字不变

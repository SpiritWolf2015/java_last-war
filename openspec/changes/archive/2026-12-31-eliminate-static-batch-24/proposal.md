# Proposal

## Why

里程碑 S-24 第二十四批：收口三个无跨 scope 阻塞的纯函数/只读小簇
`SkillStateService`(2)、`StatusTypeService`(1)、`PassiveEffectService`(1)，
销 3 条基线（25 → 22，222 → 218 方法）。

## What Changes

- 三个类改实例方法 + `final`；`StatusTypeService` / `PassiveEffectService`
  补 `@Inject` 无参构造以消除 `Dagger/MissingBinding`。
- 4 个 @BattleScope 调用方经 `@Inject` 构造注入；`StatusEffectManager` /
  `PassiveSkillInstance` 经构造参数接收，由 `UnitRegistry` /
  `BattleEffectFactory` 传字段名，main 里不出现 `new` 三族实例。
- 目标发布后只读，第 14 步 `refs=180 targets=65` 零违规；
  补齐 `battle/target/` 业务包（临时词法工具曾误排除）的字段初始化器创建点。
- `BattleLayerContractTest` 的 dao 不得依赖 service 判据与 J5 门禁要求
  `GameUnitWriteDao` 只持有窄接口 `SkillStateAccess`；其实现类
  `SkillStateAccessImpl`（InBattleDao）承载谓词逻辑且不持有 service，
  `@Provides @BattleScope` 绑定，避免反向依赖。`BattleThreadGateNoDuplicationTest`
  的 L0 承载者计数同步 15 → 16。

## Impact

- 第 19 步 `files=22 methods=218 allowlist=22 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-24：纯函数目标 final 只读 + @Inject 构造 + 工厂传字段名的收尾形态稳定；
  `battle/target/` 是业务包而非构建产物，SHALL NOT 被词法工具按 `target` 排除。
- 剩余 22 类含多个 @Singleton 组件调用方的跨 scope 簇
  （`BattleValueFactoryDao` / `HeroService` / `BattleUserInfoService` 等），
  需继续逐簇论证上下文通道或方法参数迁移。

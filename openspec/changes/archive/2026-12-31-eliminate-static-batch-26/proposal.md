# Proposal

## Why

里程碑 S-26 第二十六批：收口 `CampRelationService`(8) 与
`ProcessGameObjectCampQueryDao`(1)，销 2 条基线（19 → 17，193 → 184 方法）。

## What Changes

- `ProcessGameObjectCampQueryDao` 纯 getter 改实例方法 + `final`；
  `CampRelationService` 8 个阵营谓词改实例方法 + `final`，并去掉
  `@BattleScope` 变为 unscoped（无状态纯函数，其依赖 `ProcessGameObjectCampQueryDao`
  亦为 unscoped），使 @Singleton 显式工厂也可经编译期图取得实例，
  SHALL NOT 因此新增 @Singleton 组件对 @BattleScope 的依赖。
- 4 个 @BattleScope 调用方与 `HeroAutoAttackService` 注入 dao / service；
  `EffectConfig` / `SkillConfig` / `GameUnitSightAdapter` 经构造参数接收 service，
  由 `SkillConfigManager` / `DamageService` / `SightSystem` /
  `BuffSightObject` / `PassiveSightObject` 等持有者传字段名。
- `TargetSelectionService` / `RobotAcquireTargetAction` /
  `SceneRuntimeConfiguration` / `SceneRuntimeBootstrap` 显式工厂链逐级补参数，
  启动壳经 `SkillConfigManager.getCampRelationService()` 取实例，
  main 里不出现 `new` 三族实例；`battle/target/` 业务包创建点单独补齐。
- `SkillConfigManager` 保留无参兼容构造（语义锁 `SceneConstructorInjectionTest`
  要求），显式置 null，SHALL NOT 作为第二套装配入口。

## Impact

- 第 19 步 `files=17 methods=184 allowlist=17 violations=0`；
  第 14 步 `refs=194 targets=67 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=381 compliant=308`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-26：无状态纯函数目标可去 `@BattleScope` 变 unscoped，使 @Singleton
  显式工厂链与 @BattleScope 图共用同一份编译期构造，避免窄接口实现类分离；
  其依赖亦须为 unscoped，否则触发 `IncompatiblyScopedBindings`。
- 剩余 17 类多为 @Singleton 组件调用方簇与基线中间 service 链，继续按簇推进。

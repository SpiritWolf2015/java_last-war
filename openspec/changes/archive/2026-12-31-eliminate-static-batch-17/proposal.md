# Proposal

## Why

里程碑 S-17 第十七批：一次收口最大扇入 `ProcessGameUnitQueryDao`(71) 与
其静态调用链上的 `SkillManager`(1)，销 2 条基线（35 → 33，573 → 501 方法），
验证「大扇入同族 dao + 工厂窄接口 + 跨行调用点」批量形态。

## What Changes

- 新增 `process/dao/ProcessGameUnitQueryAccess` 窄接口（71 个查询入口，
  由目标类签名生成）；`ProcessGameUnitQueryDao implements ProcessDao, ProcessGameUnitQueryAccess`，
  71 个 static 方法改实例方法；`SkillManager` 的 1 个 private static helper 同批改实例。
- `BattleCapabilityModule` 加 `@Provides @BattleScope ProcessGameUnitQueryAccess` 绑定；
  9 个同族 `@Inject` 调用方直接注入 dao；`AiBehaviorService` / `SkillManager` /
  `StatusEffectManager` 的构造参数改窄接口；`BattleAiFactory` / `UnitRegistry`
  两个 `@BattleScope` 工厂注入窄接口并把字段名传给 main 里的运行期对象，
  SHALL NOT 在 main 里 `new` 三族实例。
- 455 处静态调用点（含跨行 `ProcessGameUnitQueryDao\n .getXxx(` 与源码断言字符串）
  改实例形式；约 120 处测试 / 夹具创建点补参数与 import。

## Impact

- 第 19 步 `files=33 methods=501 allowlist=33 violations=0`；
  第 14 步 `refs=174 targets=63 allowlist=34 violations=0`、第 18 步 `hits=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-17：大扇入同族目标可批量收口——调用方与工厂按契约族分组，
  同族调用方直接注入实现类型，跨族工厂经窄接口传字段名；
  窄接口可由目标类方法签名生成，SHALL 覆盖字段调用的全部入口。
- 词法工具补充：跨行 `ClassName\n .method(` 形态、含 `extends Caller` 文件里
  `super(` 的误匹配须按类体位置复核；main 创建点只传字段名、不追加实参。
- 剩余 33 类可按同形态继续按簇推进。

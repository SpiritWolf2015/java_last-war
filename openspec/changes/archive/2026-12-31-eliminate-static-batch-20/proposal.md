# Proposal

## Why

里程碑 S-20 第二十批：收口 `GameUnitQueryService`(45)，销 1 条基线
（29 → 28，408 → 363 方法），复用 S-17/S-18 的「窄接口 + 分组注入 +
工厂传字段名」形态。

## What Changes

- 新增 `GameUnitQueryAccess` 窄接口（44 个公开入口，由目标类签名生成）；
  `GameUnitQueryService implements InBattleService, GameUnitQueryAccess`，
  45 个 static 方法改实例方法。
- `BattleCapabilityModule` 加 `@Provides @BattleScope` 绑定；
  6 个 `@Inject` 调用方注入窄接口，`BuffInstance` / `PassiveSkillInstance` /
  `AttributeModificationRecord` 经构造参数接收窄接口；
  `BattleEffectFactory`（@BattleScope）注入窄接口并把字段名传给 main 里的
  运行期对象，`BuffInstance` 再传给 `AttributeModificationRecord`。
- 43 处静态调用改实例形式，创建点补参数与 import；
  `BattleUnitAccessRouting` 的 Javadoc 引用保持原类名。

## Impact

- 第 19 步 `files=28 methods=363 allowlist=28 violations=0`；
  第 14 步 `refs=174 targets=63 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 11 步 J 门禁零违规；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-20：验证「@BattleScope 大扇入 service + 两层运行期工厂链」可一次收口；
  工厂链每级只传字段名，main 里不出现 `new` 三族实例。
- 剩余 28 类多为含 `@Singleton` 进程组件调用方的跨族簇
  （`GameUnitTableDao` / `GameUnitWriteDao` / `BattleValueFactoryDao` 等），
  需专门论证组件绑定位置，SHALL NOT 靠改 scope 注解放行。

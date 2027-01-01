# Proposal

## Why

里程碑 S-9 第九批：建立「簇整体改造」范式——静态纯函数 service 与其对应的
dao 具名写入入口互相静态调用，若只改 dao 会在 service 的 static 上下文里
拿不到实例；必须把 service + dao 同批改实例方法，service 注入 dao，
再把 service 注入到簇外调用方。本批选 InBattle 同族最小簇
`AttributeValueService` / `AttributeValueWriteDao` /
`AttributeModifierService` / `AttributeModifierWriteDao`，销 4 条基线
（49 → 45，635 → 626 方法）。

## What Changes

- 4 个类的 9 个 static 方法改实例方法，两个 `*WriteDao` 改 `final`。
- 两个 service 各加 `@Inject` 构造注入对应 dao；`HeroAttribute`
  （`InBattleService`，簇外唯一调用方）构造补 2 个 service 参数，
  18 处静态调用改实例形式；`AttributeModifierService` 类注释中
  「静态纯判定方法」的旧描述同步订正。
- 全库同款正则替换调用点 `Target.method(` → `field.method(`，
  两类契约同属 InBattle 族，不新增第 14 步跨族引用。
- `HeroAttributeTest` 与语义锁 `BattleLayerContractTest` 的 12 处
  `new <Service>()` / `new HeroAttribute(...)` 创建点补 dao 参数与 import。

## Impact

- 第 19 步 `files=45 methods=626 allowlist=45 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-9：簇整体改造范式定型——先按「目标族 vs 调用方族」筛同族簇，
  再整簇去 static + service 注入 dao + 簇外调用方注入 service，
  最后补创建点；同族簇不触发第 14 步跨族引用与 Dagger scope 冲突。
- 剩余 45 类里 `BattleInfoWriteDao` / `BattleUserInfoWriteDao` /
  `GameObjectWriteDao` / `HeroWriteDao` / `NpcWriteDao` /
  `PassiveEffectConfigWriteDao` / `PassiveSkillConfigWriteDao` /
  `Vector3WriteDao` 等仍可按同形态按簇推进。

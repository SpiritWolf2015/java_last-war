# Proposal

## Why

里程碑 S-10 第十批：继续收口静态函数。先实证 `ProcessNpcQueryDao` +
`NpcService` 簇，发现两类硬约束叠加导致整簇改造不可行，回退后改用
「词法批量注入工具 + 编译反馈」范式，收口 2 个低风险同族 dao，
销 2 条基线（45 → 43，626 → 622 方法）。

## What Changes

- `NpcWriteDao`(3) / `DamageResultWriteDao`(1) 改实例方法 + `final`；
  同族调用方 `BattleSpawnSystem` / `DamageResultService` 经 `@Inject`
  构造持有实例，调用点改实例形式，24 处测试 / 夹具创建点
  （含 2 处子类 `super(...)`）补参数与 import。
- `DamageResultService` 原为隐式无参构造，补 `@Inject` 带参构造与
  `javax.inject.Inject` import。
- 词法工具固化的四类形态：整类去 `static`、全库调用点替换、
  `@Inject` 构造注入、`new`/`super` 创建点补实参 + import 自动补齐。

## Impact

- 第 19 步 `files=43 methods=622 allowlist=43 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- 实证两类阻塞并登记为后续专门课题：
  ① `UnitBroadcastListener` 由 `BattleUnitEventBridgeService` 在 main 里
  `new` 构造，给它注入三族实例会让第 18 步检出 `UNDECLARED_DI_NEW`；
  ② 让 InBattle 调用方持有非只读 Process 目标（如 `NpcService`）会触发
  第 14 步 `UNDECLARED_CROSS_SCOPE_TARGET`，而基线只减不增。
- 后续批次 SHALL 先按「目标族 / 调用方族 / main 创建点 / 目标只读性」
  四维筛选，再改造；撞约束的类留专门子批论证窄接口或调用点迁移，
  SHALL NOT 靠扩基线、改判据或加具名例外放行。

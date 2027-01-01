# Proposal

## Why

里程碑 S-22 第二十二批：收口最大簇 `GameUnitTableDao`(66)，销 1 条基线
（27 → 26，349 → 283 方法），解决含 `@Singleton` 进程组件调用方的跨 scope 难题。

## What Changes

- 新增 `GameUnitTableAccess` 窄接口（66 个具名更新入口，由目标类签名生成）；
  `GameUnitTableDao implements InBattleDao, GameUnitTableAccess`，66 个 static
  方法改实例方法；`BattleCapabilityModule` 加 `@Provides @BattleScope` 绑定。
- **@Singleton 调用方解法**：`BattleService`（由 `BattleServiceComponent` 构造）
  SHALL NOT 直接注入 `@BattleScope` 绑定；`BattlePhaseContextAccess` 窄接口补
  `gameUnitTableAccess()` 方法，由 @BattleScope 图构造的
  `BattlePhaseContextAccessImpl` 注入并返回，`BattleService` 经方法参数
  `context` 访问。SHALL NOT 让 `BattleCapabilityBundle` 新增 getter
  （`BattleContextViewContractTest` 锁定其能力域方法集合与 248 个声明方法）。
  6 个 mock context 的测试补 `lenient()` stub。
- `GameUnitWriteDao.setTarget`（基线类）保持 static，改为接收窄接口方法参数；
  3 处调用点由 `BattleUnitCombatService` 传入字段名。
- 116 处调用点改实例形式；`BattleUnitCombatService` /
  `BattleUnitBehaviorService` / `BattleEffectFactory` 注入窄接口；
  `BuffInstance` / `AttributeModificationRecord` 经构造参数接收，
  两级工厂链只传字段名，main 里不出现 `new` 三族实例。

## Impact

- 第 19 步 `files=26 methods=283 allowlist=26 violations=0`；
  第 14 步 `refs=178 targets=64 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 11 步 J 门禁零违规；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-22：大簇跨 scope 解法定型——@Singleton 调用方经
  `BattlePhaseContextAccess` 方法参数拿窄接口，既有基线类的单点调用改
  方法参数，均不新增 @Singleton 组件对 @BattleScope 绑定的依赖，
  也不触碰 `BattleCapabilityBundle` 的语义锁方法集合。
- 窄接口生成、调用点替换、工厂链传字段名、重复声明清理均由词法工具与
  编译迭代完成；`super(...)` 首句与字段重复是高频编译坑。
- 剩余 26 类多为同类跨族簇与基线中间 service 链，继续按簇推进。

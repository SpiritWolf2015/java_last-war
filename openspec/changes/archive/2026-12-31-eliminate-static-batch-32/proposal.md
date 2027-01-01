# Proposal

## Why

里程碑 S-32 第三十二批：收口 `BattleUserInfoService`(12) / `BattleUserInfoWriteDao`(15)，
销 2 条基线（5 → 3，96 → 69 方法）。

## What Changes

- 两类改实例方法 + `final` + 去 `@BattleScope`；`BattleUserInfoService` 经 `@Inject`
  构造持有 dao 具名入口，并实现新增窄接口 `BattleUserInfoAccess`（12 方法签名）。
- `BattleUserInfoAccess` 的 `@Provides` 挂 `SceneMiscModule` 与 `BattleCapabilityModule`；
  `SceneMiscComponent` / `SceneRuntimeComponent` 新增 `battleUserInfoAccess()` provision 方法，
  复用 S-31 已建立的显式工厂链。
- 7 个 service 调用方注入窄接口，5 个 dao 调用方注入 `BattleUserInfoWriteDao` 具体类
  （同族 service → dao 方向）；`BattleMovementAppService` 的 `@Inject` 委托构造
  SHALL 保持 `this(...)` 为构造体首句，参数经委托链传递。
- 测试侧新增 `BattleUserInfoServices` 夹具，批量切换静态调用点与 26 个测试文件的
  构造参数、反射注入、`super(...)` 调用与 `BattleHeroTypeAssignerWiringTest` 签名锁。
- 构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。

## Impact

- 第 19 步 `files=3 methods=69 allowlist=3 violations=0`；
  第 14 步 `refs=214 targets=71 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=387 compliant=310`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-02）

- S-32 复用 S-31 的共享窄接口 module 范式，并区分「service 实现类窄接口」与
  「同族 dao 具体类型」两条注入路径；显式工厂链只需追加组件 provision 方法。
- 折行 SHALL NOT 直接按行宽切断字符串字面量；Checkstyle 120 行宽收尾须避开
  长日志模板，且委托构造的 `this(...)` 必须保持首句。
- 剩余 3 类为 `HeroService` / `HeroWriteDao` / `BattleValueFactoryDao`。

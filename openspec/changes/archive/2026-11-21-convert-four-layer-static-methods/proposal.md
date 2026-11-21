# Convert Four-Layer Static Methods to Instance Methods

## Why

上一轮把 41 个静态 Service 改名 `XxxUtils` 并去掉 `implements InBattleService` 后，
仍有一批**声明了四层契约的实现类**里含有 `static` 方法。实测 18 个类共 59 个
（58 个 `private` helper + 1 个 `public` 静态工厂），另有 2 个**包级私有**
`static` 方法（无可见性修饰符，第一轮正则漏网）：`ServerSession.resolveInboundPeers`
与 `MapFileNavMapLoader.deriveTriBlocks`。

按 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 与用户既定规则，
controller / service / dao 类里禁止有静态函数（静态常量字段除外），
这些应改成实例方法。

## What Changes

- 60 个 `static` helper 去掉 `static` 变实例方法；它们是类内自调用的纯函数，
  调用点不变。
- 3 类特殊情况按语义迁移，不生硬改签名：
  - `GridNavMap.createDefaultBattleMap()`（`InBattleDao` 的 public 静态工厂）
    → 新建 `GridNavMapFactory`（`InBattleService` 实例类）承接，20 处调用点改走实例工厂。
  - `BattleCombatAppService` 静态嵌套类 `SkillRequestResolution` 的
    `of/direct/invalid` 三个返回自身类型的静态工厂 → 移到外层类作为实例方法，
    9 处调用点去掉类名前缀。
  - `BattleUnitMovementService` / `NavigationService` 的
    `static final A_STAR_OPTIONS = createAStarOptions()` 静态字段初始化
    → 改为实例 `final` 字段并按实例字段命名规范改名 `aStarOptions`。
- 两处测试反射/静态调用同步：`NavMapFallbackCoverageTest` 反射 receiver 传实例；
  `ServerSessionInboundPeerTest` 用 `mock(ServerSession.class, CALLS_REAL_METHODS)`
  免构造调用真实实例方法（构造器会启动虚拟线程，不宜直接 new）。
- 静态常量字段（`static final` 常量、`LOGGER`、`FALLBACK_*`、`A_STAR` 等）按规则保留。

## Impact

- 全库 162 个声明四层契约的实现类，`static` 方法复核为 **0**。
- 纯结构重构，零行为变更；全库 `mvn clean test` BUILD SUCCESS，
  `python scripts/ci/check_all.py` 8 步全绿。
- 结构 diff 审查 report 4 条 P1（新增/删除方法），属停服更新范围，不阻断。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节**不同步对应服务器知识库**。
- 无新增可观察行为，不写 delta spec。

# Design: Convert Four-Layer Static Methods to Instance Methods

## Decisions

### D1 · 范围判定以"声明四层契约"为准

扫描全库 `src/main/java`，筛出类声明 `implements` 命中
`InBattleController/Service/Dao/Pojo`、`Process*` 或 `TcpSession*` 的类，
再在这些类里找 `static` 方法。判据用 `clean_java()` 剔除注释/字符串后的形态：
行含 `static` 与 `(`，且 `(` 在 `=` 之前（排除字段初始化），
排除 `static final` 常量字段与静态嵌套类声明。
上一轮改名后的 41 个 `XxxUtils` 已不声明契约，天然不在本轮范围内——
它们的 `static` 是工具类合规用法。

### D2 · 普通 helper 直接去掉 `static`

58 个 `private` / `protected` helper 与 2 个包级私有方法都是纯函数、只在类内
自行调用，去掉 `static` 后所有调用点仍在实例上下文里，无需改调用点。
编译驱动验证：第一次编译只报 `SkillRequestResolution` 与 `GridNavMap` 两类静态工厂问题，
说明其余 helper 的静态上下文调用不存在。

### D3 · 静态工厂不生硬改成实例方法（鸡生蛋）

返回自身类型的静态工厂若改成实例方法，调用方需要先有实例才能创建实例，
语义倒置。三类分别处理：

- `GridNavMap.createDefaultBattleMap()`：新建 `GridNavMapFactory`
  （`implements InBattleService`，符合"新增类须声明一个层次契约"），
  实例方法 `createDefaultBattleMap()`；`GridNavMap` 删除该静态方法。
  20 处调用点改为 `new GridNavMapFactory().createDefaultBattleMap()`，
  调用方按需补 import 并由 `spotless:apply` 重排。
  `BattleSession` 的 `private static final DEFAULT_NAV_MAP` 仍可这样初始化
  （表达式里有实例，静态字段初始化允许调用实例方法）。
- `BattleCombatAppService.SkillRequestResolution.of/direct/invalid`：
  从静态嵌套类移到**外层类**作为 `private` 实例方法，返回
  `new SkillRequestResolution(...)`（外层可访问嵌套类私有构造器）；
  9 处 `SkillRequestResolution.xxx()` 改为 `xxx()`。
- `battle-layer-isolation-gate/spec.md` 亦明确"返回自身类型的静态工厂
  SHALL NOT 因全局反查断言被否决"，本决策与之一致。

### D4 · `static` 字段初始化器调用 helper

`BattleUnitMovementService` / `NavigationService` 的
`private static final A_STAR_OPTIONS = createAStarOptions()` 在 helper 变实例方法后
无法从静态初始化器调用。改为 `private final ... aStarOptions = createAStarOptions()`：
实例字段初始化在构造时执行，语义不变（每实例一份无状态配置对象，符合 A2）。
按实例字段命名规范把 `A_STAR_OPTIONS` 改名为 `aStarOptions`，同步 4 处引用；
否则 checkstyle `MemberName` 报 2 条 warning。

### D5 · 测试的静态调用与反射

- `NavMapFallbackCoverageTest` 用 `Method.invoke(null, ...)` 反射调
  `MapFileNavMapLoader.loadFromFile`（原 static）。改实例方法后 receiver 须为实例：
  `m.invoke(new MapFileNavMapLoader(), mapId, file)`；该类为 public final、
  有隐式无参构造、构造无副作用。
- `ServerSessionInboundPeerTest` 7 处 `ServerSession.resolveInboundPeers(...)` 静态调用。
  `ServerSession` 构造器会启动虚拟线程，不宜在测试里 new；改用
  `mock(ServerSession.class, CALLS_REAL_METHODS)`（common 已有 mockito-core），
  `resolveInboundPeers` 是不依赖实例字段的纯函数，真实方法体可直接调用。

### D6 · 验证策略

先 `clean test-compile` 让 javac 精确暴露静态上下文问题，再逐处修；
`mvn clean test` 全库回归；`check_all.py` 覆盖 spotless/checkstyle/形态/结构 diff/
契约测试。最后用独立复核脚本扫描 162 个四层契约实现类确认 `static` 方法为 0。

## Architecture Principles Compliance（检查项 1-18）

| 条目 | 是否触及 | 说明 |
|---|---|---|
| 1-7 SOLID | 否 | 无职责/继承/依赖变化；工厂类按 SRP 单独承担构造 |
| 8 A1 | 否 | `BattleSession` 只多了 import 与调用点改写，未塞业务实现 |
| 9 A2 | 是（正向） | `A_STAR_OPTIONS` 由静态全局改为实例字段，符合"业务状态不进静态全局" |
| 10-16 | 否 | 虚拟线程 / Nacos / 路由 / 移植保真 / GUID / 线格式 / 只读源码均未触及 |
| 17 A10 一文件一主体 | 是 | 新增 `GridNavMapFactory.java` 为单类文件、无嵌套类型/lambda/enum-switch，合规；存量嵌套类型仍由豁免清单登记 |
| 18 A10 结构变更 | 是 | 方法增删/签名变化随停服更新发布；patch 发布须 `check_hotswap_structural_diff.py --patch-mode` 阻断 |

## Risks

- 静态工厂迁移涉及 20 处调用点，风险在遗漏；由 `clean` 全量编译与全库测试兜底。
- 反射测试对方法形态敏感，已逐一改为实例 receiver 并全量回归。

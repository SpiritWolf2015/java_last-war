# Design

## 背景

`BattleService.java:41-42 / 49-50` 当前形态：

```java
@Autowired(required = false)
private BattlePhaseDurationConfig battlePhaseDurations = new BattlePhaseDurationConfig();

@Autowired(required = false)
private HeroBirthConfigManager heroBirthConfig = new HeroBirthConfigManager();
```

两个类都已经是 Spring `@Component`（`HeroBirthConfigManager.java:26`、
`BattlePhaseDurationConfig.java:16`），字段初始化 `new` 出来的实例会在注入阶段被覆盖后丢弃，
等于"容器里一份 + 手工一份"两套入口并存。这正是 `.codebuddy/rules/禁止手写进程级单例.md` §3 第 3 条
点名的反面形态。

## 决策 1：改为必填注入，去掉 `required = false` 与 `new`

```java
@Autowired
private BattlePhaseDurationConfig battlePhaseDurations;

@Autowired
private HeroBirthConfigManager heroBirthConfig;
```

- 两个 bean 都由 scene-server 组件扫描覆盖（`sceneserver.config` 包），容器启动必然存在；
  用 `required = true` 可以在装配失败时**快速失败**，而不是静默退化到手工实例
  （静默退化正是当初"配置加载时机不可观测"的根因）。
- 副作用消除：`HeroBirthConfigManager()` 构造里直接 `load()`（`HeroBirthConfigManager.java:50-52`），
  去掉 `new` 后启动阶段不再重复解析一遍出生点 XML，重复告警日志消失。

## 决策 2：保持字段注入，不改成构造器注入

`BattleService` 现有 7 个依赖字段全部是 `@Autowired` 字段注入，且已有 5 个测试类通过
`setField(...)` 反射装配。改构造器注入会让这些测试全部重写，收益（不可变性）与改动面不成比例。
保持文件内风格一致：字段注入。

## 决策 3：无容器场景按规则"显式 new 后注入"，不留中间态

规则 §5 要求：单测直接 `new` 被测类时，依赖 SHALL 用 mock 后反射注入或显式 new 一个。

受影响测试（直接 `new BattleService()` 且触达这两个字段）：

| 测试 | 触达字段 | 处理 |
|---|---|---|
| `BattleServiceHeroAppearNotifyTest:104` | heroBirthConfig（`calcHeroSpawn` → `getHeroBornPos`） | 反射注入真实实例 |
| `BattleServiceHeroVarietyBootstrapTest:175` | heroBirthConfig | 反射注入真实实例 |
| `BattleServiceSelectRunePhaseTest` ×6 | battlePhaseDurations（选符文/加载 deadline） | 反射注入真实实例 |
| `BattleStateDurationTest:67` | battlePhaseDurations | 已有 `setField`，无需改 |
| `BattleServiceFinishBattleReportTest:53` | 不触达两个字段 | 无需改 |

反射注入复用各测试类已有的 `private static void setField(Object, String, Object)` 工具方法，
与 `BattleServiceHeroVarietyBootstrapTest:179` 注入 `heroTypeAssigner` 的既有写法完全一致。

## 决策 4：范围一并纳入 `battlePhaseDurations`

与 `heroBirthConfig` 同文件、同形态、同规则违规。分开做要跑两轮回归，合并进本 change
一次做完。

**不在本 change 范围内**：`BattleSession.java:185-339` 的 8 个 `private XxxConfigManager x = new XxxConfigManager()`
（无 `@Autowired`）。那里是"每战斗 `new BattleSession` 时手工装配进程级单例"，属于另一个问题
（应由 `BattleSessionRuntimeFactory` 注入后传入），改动面大，单独登记。

## 决策 5：不新增测试类

新增行为是"注入方式"而非业务语义，无法用单测断言"字段没有 `new`"。
现有 5 个测试类改造后保持通过，即为回归证明。
`HeroBirthConfigManagerTest` 已覆盖出生点取值，不受影响。

## 风险

- 若某个未被 grep 到的调用路径在容器外构造 `BattleService` 且未注入这两个字段，会从
  "用兜底实例"变成 NPE。已全量检索 `new BattleService(`（5 个测试类），无生产代码路径。
- `mvn -pl scene-server test` 需全绿。

# HeroBirthConfigManager 改为 Spring 进程单例

## 1. Context

上一轮为了修「英雄看不到」新增了这个类，当时直接照抄了 `CommonWildMonsterConfigManager` 的
手写单例写法。现在要改成 Spring bean，有两种可选形态：

| 形态 | 说明 | 评价 |
|---|---|---|
| `@Component` + 构造里加载 | 与 `SsLocalCfgManager` 一致：容器保证进程内一份 | 选这个 |
| `@Component` + `@PostConstruct init()` | `SsLocalCfgManager` 的写法，构造与加载分离 | 也可行，但本类只有一次加载，放构造里更简单 |

选择 `@Component` + 构造里加载：本类没有"重新加载"或"注入依赖"的需求，构造里一次性加载最直白。

## 2. 决策 1：`getInstance()` 直接删除，不留兼容方法

留一个 `getInstance()` 兼容旧调用会制造"两个入口"的错觉。全仓库引用点只有三处：

- `BattleService.java:49`（字段缺省值）
- `HeroBirthConfigManagerTest`（3 处）

一并改掉即可，不留 deprecated 兼容壳。

## 3. 决策 2：`BattleService` 保留 `@Autowired(required = false)` + 字段缺省

`BattleService` 的既有单测（`BattleServiceHeroAppearNotifyTest`、`BattleServiceSelectRunePhaseTest` 等）
都是 `new BattleService()` + 反射注入 mock。若字段改为纯 `@Autowired`，单测里该字段为 null，
`calcHeroSpawn` 会 NPE。

所以沿用该类已有的 `BattlePhaseDurationConfig` 模式：

```java
@Autowired(required = false)
private HeroBirthConfigManager heroBirthConfig = new HeroBirthConfigManager();
```

区别在于：缺省值是 `new`（每次新建），而不再指向静态单例——单测之间不会共享状态。

## 4. 决策 3：构造改 public

Spring 用 public 构造实例化；测试也要 `new`。私有构造只对手写单例有意义，一并去掉。

## 5. 不改动的东西

解析字段（`MapID` 属性、`Camp`、`HeroBirthCoordinates`、`Orientation`）、
`(mapId, camp)` 索引、回退顺序（同 camp 的 1001 → camp 1 → 内置常量）、
warn 文案，全部保持原样——本次是生命周期改造，不是行为改造。

## 6. 验证

- `HeroBirthConfigManagerTest` 三个用例改构造方式后仍全绿（泉水坐标、回退、越界）
- `BattleServiceHeroAppearNotifyTest` 的出生点断言（泉水点 + 半径 200 环）仍全绿
- 全量 `mvn test`；重启 all-in-one 确认日志仍有 `[HeroBirthCfg] loaded mapCount=...`
  且英雄仍出现在泉水起始点

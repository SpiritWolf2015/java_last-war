# 手写静态单例 → Spring 进程单例

## 1. Context

11 个类（清单见 proposal.md）用 `private static final X INSTANCE = new X();` 保证进程内一份。
工程里已有两套进程级配置的写法：

- Spring：`SsLocalCfgManager`（`@Component` + `@PostConstruct init`）、`BattlePhaseDurationConfig`
- 手写单例：上表 11 个

两套并存本身不是 bug，但它让"配置什么时候加载、加载失败会怎样"变得不可观测。
上一轮排查"英雄走不动"时，`NavMapManager` 的 fallback warn 与 `HeroBirthCfg` 的加载日志
散落在不确定的首次调用点里，定位成本明显偏高——这是本次改造的直接动因。

## 2. 决策 1：保留 getInstance() 作为过渡桥接，而不是一次删干净

`getInstance()` 的调用点有 222 处，且其中一部分在 `static` 上下文里（工具类 / 静态方法），
无法直接改注入。一次删干净意味着这 222 处要么全改成注入，要么先把 static 调用链改造一遍——
无法分批验证。

选择：

```java
@Component
public class XxxManager {
    public XxxManager() { load(); }

    // TODO(springify-scene-config-singletons 二期)：调用点改为注入后删除本方法
    public static XxxManager getInstance() {
        XxxManager bean = ApplicationContextProvider.getBean(XxxManager.class);
        return bean != null ? bean : new XxxManager();
    }
}
```

- 生产环境：容器启动时创建 bean，`getInstance()` 返回的就是它 —— **进程内确实只有 Spring 那一份**
- 无上下文场景（单测）：回退 `new`，每个测试用例拿到独立实例，反而更适合隔离

代价是 `getInstance()` 还在，但它不再是"静态单例的入口"，只是"拿 Spring bean 的快捷方式"。

## 3. 决策 2：加载放构造里，不引入 @PostConstruct

`SsLocalCfgManager` 用的是 `@PostConstruct init()`。但这些类没有"依赖注入后再加载"的需求，
构造里一次性加载最简单，也避免多一个生命周期方法。

例外：如果某个类的加载依赖另一个 bean（目前没有），再改成 `@PostConstruct`。

## 4. 决策 3：构造改 public 而不是保留 private

Spring 用 public 构造实例化（反射也能用 private，但 public 更直白），
且 `getInstance()` 的回退分支与单测都要 `new`。

## 5. 决策 4：DamageCalculator 一并纳入

它目前 0 处外部调用，改成 bean 的收益最小，但留着它就是"下次又要单独改一个"。
一并纳入，成本一行 `@Component`。

## 6. 决策 5：BattleService 的缺省值不再走 getInstance()

`BattleService.java:48-49` 现在是：

```java
@Autowired(required = false)
private HeroBirthConfigManager heroBirthConfig = HeroBirthConfigManager.getInstance();
```

改成 `= new HeroBirthConfigManager()`：容器里装配的是 bean，单测 `new BattleService()` 时用新建实例
（不再共享静态状态）。这与同类 `BattlePhaseDurationConfig` 字段的写法一致。

## 7. 二期分批计划（不在本 change 实施）

按调用点数量从少到多分批，每批独立跑回归：

1. `GuideHurtBuildConfigManager`(1)、`GuideBornNpcConfigManager`(2)、`HeroBirthConfigManager`(4)
2. `AltarBornNpcConfigManager`(5)、`CommonWildMonsterConfigManager`(5)、`MapObjConfigManager`(14)
3. `RobotAiConfigManager`(19)、`PassiveSkillConfigManager`(34)
4. `UnitConfigManager`(68)、`SkillConfigManager`(70) —— 这两处调用点最多，
   需要先确认 `static` 上下文里的调用如何改造
5. 全部改完后删除所有 `getInstance()` 桥接

## 8. 验证

- 单测：11 个类 bean 化后，`HeroBirthConfigManagerTest` / `BattleServiceHeroAppearNotifyTest` 等仍全绿
- 全量 `mvn test`
- 启动日志里能看到这 11 个类的加载日志集中在容器启动阶段（而不是散落在首次调用时）
- Unity 客户端进战斗：英雄出现在泉水起始点、野怪刷新、技能可用

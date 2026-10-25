# 手写静态单例 → Spring 进程单例（调用点全量注入）

## 1. Context

11 个类（清单见 proposal.md）用 `private static final X INSTANCE = new X();` 保证进程内一份，
222 处调用点通过 `Xxx.getInstance()` 取用。

工程里已有两套进程级配置的写法：Spring（`SsLocalCfgManager`、`BattlePhaseDurationConfig`）
与手写单例（这 11 个）。两套并存让"配置什么时候加载、加载失败会怎样"变得不可观测。

## 2. 决策 1：不留 getInstance() 过渡桥接

曾经考虑过"类加 @Component，getInstance() 内部改为从容器取 bean"的过渡方案，
好处是 222 处调用点一行不用动。

否决理由：桥接会让"两套入口"长期存在——`getInstance()` 依然是最省事的写法，
新代码会继续用它，等于改造只做了一半。按 Spring 最佳实践，进程级单例就应该只有注入一条路。

因此：删除全部 `getInstance()`，调用点全量改注入。

## 2.5 决策 1.5：只有进程级单例改 bean，运行时对象保持 new（重要边界）

**不是**所有持有这些 manager 引用的类都要改成 Spring bean：

- `BattleSession` 是**每战斗一个实例**，不是进程级单例
- `BattleSession` 里 `new` 出来的 service（`BattleSpawnSystem`、`BattleGuideEventService`、
  `BattleMapNpcManager` 等）、`NPC` / `Skill` / `SkillManager`、Robot 行为树节点同理
- 这些类**保持现状**——不改成 bean，也不注入 Spring 上下文

它们只是"用到"进程级单例。改造后获取方式变为：

- 所在类本身是 Spring bean → `@Autowired` 注入
- 所在类是运行时对象 → 由创建它的上层传入（构造参数或 setter），
  依赖链：容器 → `BattleSessionRuntimeFactory`（bean）→ `BattleSession` → 其 service

判断标准只有一条：**这个类进程内是不是只需要一份**。是 → Spring bean；不是 → 保持 new。

## 3. 决策 2：注入方式用字段注入 + 缺省 new

这些单例的使用方很多本身也是 Spring bean，但**单测里有大量 `new 被测类()` + 反射注入 mock**
的写法（如 `BattleServiceHeroAppearNotifyTest`）。若用构造器注入，所有单测都要改构造签名。

沿用工程既有风格（`BattleService` 的 `BattlePhaseDurationConfig` 字段）：

```java
@Autowired(required = false)
private XxxManager xxxManager = new XxxManager();
```

- 容器场景：注入的是容器里那一份，进程内单例成立
- 单测 `new` 场景：拿到新建实例，测试之间不再共享静态状态（比原来更好）

`required = false` 是为了兼容那些不在容器里的使用方（如部分测试夹具）。

## 4. 决策 3：static 上下文调用点如何处理

三类处理办法，按优先级：

1. **改成实例方法**：该 `static` 方法所在类本身是 Spring bean 或可注入，直接去掉 `static`
2. **由调用方传参**：方法签名加一个 manager 参数，由上层实例方法传入
3. **真的无法注入**：在代码里写明原因并登记后续任务，SHALL NOT 用 `getInstance()` 绕过

具体哪些调用点落在 static 上下文，改造时逐个确认（tasks 里按类登记）。

## 5. 决策 4：加载放构造里，不引入 @PostConstruct

这些类没有"依赖注入后再加载"的需求，构造里一次性加载最简单。
（若某个类将来需要依赖别的 bean，再改成 `@PostConstruct`。）

## 6. 决策 5：DamageCalculator 一并纳入

它目前 0 处外部调用，改成 bean 的收益最小，但留着它就是"下次又要单独改一个"。
一并纳入，成本一行 `@Component`。

## 7. 推进顺序（按调用点从少到多，便于分批验证）

1. `GuideHurtBuildConfigManager`(1) → `GuideBornNpcConfigManager`(2) → `HeroBirthConfigManager`(4)
2. `AltarBornNpcConfigManager`(5) → `CommonWildMonsterConfigManager`(5) → `MapObjConfigManager`(14)
3. `RobotAiConfigManager`(19) → `PassiveSkillConfigManager`(34)
4. `UnitConfigManager`(68) → `SkillConfigManager`(70)
5. `DamageCalculator`(0)

每批跑一次 `mvn -pl scene-server test`。

## 8. 团队规则同步

本次同步新增 `.codebuddy/rules/禁止手写进程级单例.md`，把上面的决策固化成团队约束：
进程级单例一律 Spring bean；禁止 INSTANCE / getInstance()；禁止 getInstance() 过渡桥接；
static 上下文要用的话改成实例方法或传参；无状态工具类例外。

## 9. 验证

- 每批 `mvn -pl scene-server test` 全绿
- 全量 `mvn test` / `mvn clean install -DskipTests`
- 全仓库 grep 确认不再有这 11 个类的 `getInstance()` 调用
- 启动日志里 11 个类的加载日志集中在容器启动阶段
- Unity 客户端进战斗：英雄出现在泉水起始点，野怪刷新与技能正常

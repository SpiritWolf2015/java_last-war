# Design（导航依赖注入与 AI 具名承载者）

## Context（实证）

第 18 步基线剩 31 条时逐条复核 3 条：

| 构造边 | 上下文 | 判定 |
|---|---|---|
| `NavMapManager\|MapFileNavMapLoader` | `@Singleton @Inject NavMapManager()` 的 `private final loader = new MapFileNavMapLoader()` | 图对象内第二套实例，SHALL 改注入 |
| `NavMapManager\|GridNavMapFactory` | 同构造器 `new GridNavMapFactory().createDefaultBattleMap()` | 图对象内第二套实例，SHALL 改注入 |
| `BattleAiFactory\|AiBehaviorService` | `@BattleScope BattleAiFactory.createForUnit(GameUnit owner)` 按 owner 的 NPC 类型装配 `AIConfig` 后构造 | A 类具名承载者，SHALL 按 S19 增补 |

## Decisions

### D1 导航依赖改注入

`MapFileNavMapLoader`（`public final ... implements ProcessService`）与
`GridNavMapFactory`（`ProcessService`）本来就只有隐式无参构造，补 `@Inject`
即成为图内 binding；`NavMapManager` 的 `@Inject` 构造器接收二者，
`this.loader = loader` 与 `factory.createDefaultBattleMap()` 逐字保持原加载顺序：
先 `loader.listAvailableMapIds()` 循环 `tryLoad(mapId)`，再发布
`NavMapSnapshotFactoryDao.queryByMapId(loaded)` 与兜底网格，最后打启动日志。

`MapFileNavMapLoader|GridNavMap` 已在 `RUNTIME_OWNER_CREATIONS` 中（按 mapId
从 `<mapId>.map` 派生网格），补 `@Inject` 不改变该具名例外；
`GridNavMapFactory|GridNavMap` 的基线本批不动，仍待后续子批收口。

### D2 BattleAiFactory 的四条判据逐条论证

第九批 design 的判定依据逐条核对：

1. **承载者是 dao / 图入口 / 工厂，且按明确主键创建**：`BattleAiFactory` 是
   `@BattleScope` 的 AI 运行时工厂，唯一创建入口 `createForUnit(GameUnit owner)`
   按 `owner`（`GameUnit` / `objGuid`）装配，并在 `owner instanceof NPC` 时
   由 `gameUnitQueryService.getBehaviorAccess(npc).resolveAiKind(npc)` 派生
   `AIConfig`；类注释明确「带运行时参数（owner）创建，构造器注入不适用」。
2. **运行期动态实例**：`AiBehaviorService implements ProcessService, AiBehaviorAccess`
   但无 `@Singleton` / `@BattleScope` 注解，是每单位一份 AI 控制器，
   类注释标注「per-battle 实例：每场战斗一份，由 BattleSession 持有」。
3. **不是 `@Singleton` / `@BattleScope` 类的第二套实例**：该类型未交编译期图，
   不存在图内同类 binding，不是兜底分支或 `session != null ? ... : new` 形态，
   与第九批 D2 的 B 类（10 条）截然不同。
4. **不是 S14 要求 `@BindsInstance` 的角色专属运行期值**：`AIConfig` 按
   NPC 类型派生，不是角色名 / 共享事件循环组那类角色专属配置值。

因此 SHALL 按 S19 逐批论证增补 `RUNTIME_OWNER_CREATIONS`（20 → 21），
同步 `RUNTIME_OWNER_LIMITED_GREEN` 真红与 `DiSingleTrackContractTest` 计数锁，
SHALL NOT 扩成可扩充豁免清单；对应基线条目销项。

### D3 门禁口径

- 第 4 步：3 个 `inject@` 构造点全部 `ProcessService` / process 合规，
  `di_contract_allowlist.txt` 仍为空。
- 第 18 步：hits 与 allowlist 同降 3 条（31 → 28），无 `UNDECLARED_DI_NEW` /
  `STALE`；`NAMED_ASSEMBLY_FACTORIES` 4 条不变。
- `mvnw.cmd -pl scene-server -am compile` 由 Dagger 注解处理器校验
  `NavMapManager` 新构造器的两个 binding 可解析。

### D4 后续路径

剩余 28 条 = scene 27 + gate 1。B 类 `GameUnitQueryService` 的 6 条静态
兜底分支有几十处静态调用点，SHALL 先按「`BattleUnitAccessFallbackService`
已由图注入三个能力域」的先例做调用链迁移，再逐批销项；
C / D 类的一次性 `new` 与构造期子对象 SHALL 按 A9 判定或改图构造；
assembly 8 条（scene 7 + gate 1）SHALL 按 S14 / `@BindsInstance` 子图
或模块子图 provision 转发收口；SHALL NOT 靠扩有限具名例外集合绕过。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：导航依赖经构造器注入、工厂只承担按 owner 创建、
基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
`NavMapManager` 构造器签名变化属 P1 结构变更，发布走停服更新。

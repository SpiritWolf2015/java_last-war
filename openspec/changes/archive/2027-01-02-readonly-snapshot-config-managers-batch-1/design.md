# Design（配置管理器只读快照化 · 首批 3 个）

## Context（实证）

J10-11 后第 14 步 `refs=166 targets=56 allowlist=19 violations=0`，第 3 步
`declared=404 allowlist=11`，全 19 步 exit=0。`BattleConfigLookupImpl`
（`InBattleService`）以 10 个字段 + 10 个构造参数跨族持有 10 个
`ProcessDao` 配置管理器，共 20 条 `refs`；其中 3 个目标的 `readonly_reasons()` 缺口：

| 目标 | 基线 refs | 缺口 |
|---|---|---|
| `GuideBornNpcConfigManager` | 2 | `non-final-class` + `mutator:register` + `public-void:register` |
| `GuideHurtBuildConfigManager` | 2 | 同上 |
| `MapObjConfigManager` | 2 | 同上 |

三者形态一致：`@Singleton` + `implements ProcessDao`，
`private final Map<...> xxx = new HashMap<>()`，
`@Inject` 无参构造调用 `loadDefaults()` → `loadFromClasspathXml` / 回退默认
→ public `register(...)` 写入可变 HashMap；查询方法只做 `get`。
外部调用面实证：三个 `register` 均无生产 / 测试外部调用点，
构造点全为 `new Xxx()` 无参构造（测试夹具 `BattleSessions`、
`ProcessSingletonSeed` 等），故保持无参构造即可零改动调用面。
内存模拟（三者 `readonly == []`）：`refs=166 targets=56`，
只产 3 条 `READONLY_TARGET_REGISTERED`，无 `REFS_INCREASE` / `STALE_COUNTS`。

判据约束（`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.3 J10）：
- 进程级只读快照 SHALL 经 JDK `List.copyOf` / `Map.copyOf` 构造期防御性拷贝，
  SHALL NOT 用裸数组或 `Collections.unmodifiableList` 只读视图；
- `readonly_reasons()` 要求 `final` 类、全 `final` 字段、无裸数组 /
  非不可变集合、无 public/protected mutator、无 `public void`；
- 达成发布后只读后 SHALL 销项，引用由只读豁免覆盖，SHALL NOT 抬高 `refs`。

## Decisions

### D1 构造期装载 → 不可变快照归一化

三个类的字段由 inline `new HashMap<>()` 改为构造期一次赋值：
`@Inject` 构造先建局部可变 `Map`，沿用既有 `loadDefaults` /
`loadFromClasspathXml` / `loadFallbackDefaults` 装载（改为接收该容器），
末尾经 `Map.copyOf` 对内外层逐层归一化后赋给 `final` 字段。
`register*` 由 public 降为 private 且显式接收局部容器，
发布后不存在任何可改写快照的可达路径；查询方法签名与行为逐字不变。

`BattleConfigLookupImpl`、`BattleConfigLookup` 接口、
`BattleCapabilityBundle` 门面、`ProcessSingletonModule` provider、
`BattleGraphInitializer` 与全部业务调用点零改动。

### D2 语义锁同步

`MapObjConfigManagerTest` 的 `@AfterEach tearDown()` 用反射
`map.clear()` 并重新 `loadDefaults.invoke(instance)` 重置单例状态；
只读快照化后 `clear` 必然抛 `UnsupportedOperationException`，
`loadDefaults` 签名也变了。改为 `@Test` 真红断言「快照字段的 `clear`
SHALL 抛 `UnsupportedOperationException`」，锁强度不放宽
（把「可重置」语义换成「不可变」语义）。其余 12 个查询用例逐字不变。

### D2b 测试注入路径改为 Mockito 打桩

`BattleMapNpcManagerTest` 有 2 处通过 `mgr.register(mapId, cfg)` 注入自定义静态
NPC 配置（此前按变量名未命中的搜索遗漏）；只读快照化后 public `register` 退场，
两处改为局部 `mock(MapObjConfigManager.class)`（inline mock maker 支持 `final` 类）
并 `when(mgr.getConfigs(mapId)).thenReturn(List.of(cfg))`。
setUp 仍返回真实 `new MapObjConfigManager()`，保证 3 个 `realXml` 用例
（mapId=1000 / 1001 的 12 / 14 个静态 NPC）继续读到 XML 装载的只读快照，
`BattleMapNpcManager.loadMapConfigNpc` 的 `getConfigs` 调用面不变。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 19 → 16，
`GameUnit|11|4|owner-thread-writable` 与其它 15 条保持原样。
销项后 `refs=166 targets=56 allowlist=16 violations=0`；
主 spec 新增 S21，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 三个类改 `final` + 构造期局部容器装载 + `Map.copyOf` / `List.copyOf`
  逐层归一化后，`readonly_reasons()` 实测返回空列表；第 14 步先如实报
  3 条 `READONLY_TARGET_REGISTERED`，销项后
  `refs=166 targets=56 allowlist=16 violations=0`，与内存模拟一致。
- 首轮 `test-compile` 暴露 `BattleMapNpcManagerTest` 2 处 `mgr.register` 注入；
  全库测试再暴露 3 个 `realXml` 用例依赖 setUp 的真实实例。最终两处注入改
  局部 mock + `getConfigs` 打桩，setUp 保持真实快照实例，全库测试 exit=0。
- 全 19 步 exit=0：第 3 步 `declared=404 allowlist=11`、
  第 4 步 `points=402 compliant=310`、第 15 / 16 / 17 / 18 / 19 步零违规；
  `openspec validate --changes --strict` / `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S21，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：只读目标结构上不可变、依赖方向不变、
构造期防御性拷贝、不改判据 / 不扩基线。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

# Design（剩余三类契约对齐）

## Context（实证）

J10-2 的贪心回退与 J10-3 的 32 处调用点收口后，
`GameObject` / `GameObjectCamp` / `AttributeType` 仍以
`declared=battle measured=process` 登记在第 3 步基线里，
且 J10-3 已实证「临时改为 `ProcessPojo` 后第 17 步零违规」。

本批临时对齐 3 个类后实测：
- 第 14 步 `refs=171 targets=57 allowlist=34 violations=0`：
  `refs` 由 162 升 9、`targets` 由 55 升 2，全部是已只读、未登记目标的
  同族引用转跨族引用，由 `evaluate()` 的只读豁免覆盖；
  SHALL NOT 以抬高基线计数放行；
- 第 15 步 P3、第 17 步 X1/X2/X3 零违规；
- 第 3 步在基线未销项时报 `violations=3 stale=3`，
  按规则 7 「SHALL 对齐契约声明并销项」同批完成。

语义锁连锁：
1. `MessageHandlerManagerScopeContractTest` 的基线计数锁（16 条）；
2. `BattleLayerContractTest` B 档清单含 `AttributeType` / `GameObjectCamp`，
   D1 档断言锁定 `GameObject` 仍被 `InBattlePojo` 扫描到；
3. `alignedProcessPojoClassesShallBeClean` 清单（J10-2 建立，5 个类）。

## Decisions

### D1 三类只改契约声明

`GameObject`（abstract，`@Getter @Setter` 纯字段 + 构造器）、
`GameObjectCamp`（`@Getter` enum）、`AttributeType`（`@Getter` enum）
由 `InBattlePojo` 改 `ProcessPojo`，注解、字段、构造器与方法体逐字不变。
三者按 P3：enum 豁免，`GameObject` 有 Lombok 注解且零手写方法。

### D2 销 3 条基线并同步三处语义锁

`thread_ownership_contract_scope_allowlist.txt` 16 → 13；
`MessageHandlerManagerScopeContractTest` 计数锁 16 → 13；
`BattleLayerContractTest`：
- B 档清单移除 2 个 FQN（7 → 5，DisplayName 同步）；
- `alignedProcessPojoClassesShallBeClean` 清单扩到 8 个（5 + 本批 3）；
- `batchD1GameObjectShallBeCleanAndUnregistered` 由
  「SHALL 仍被 InBattlePojo 扫描到」改为
  「`ProcessPojo.class.isAssignableFrom(...)`」并保留零手写方法断言，
  锁强度不放宽。

### D3 门禁口径

第 3 步 `declared=402 allowlist=13 violations=0`；第 14 步
`refs=171 targets=57 allowlist=34`；第 4 步 `points=360 compliant=298`、
第 18 步 `hits=0`、第 15 / 16 / 17 步零违规，全 18 步 exit=0。

### D4 里程碑收口状态

本批后第 3 步基线剩 13 条：12 条 `declared=battle measured=process`
（`AttributeModifier` / `AttributeValue` / `HeroAttribute` / `Position` /
`Vector3` / `GameUnit` / `Hero` / `NPC` / `GoodsConfig` / `GoodsManager` /
`WorldPoint` 与 `VirtualThreadServerFramework` 的 tcpsession 错位），
1 条反方向错位（`PassiveSkillManager declared=process measured=battle`）。
其中 `WorldPoint` 是 record（P3 形态待论证）、`GameUnit` 等被大量
InBattle 层持有的 pojo 需先重复 J10-3 的调用点收口、
`PassiveSkillManager` 改契约会让 `PassiveSkillConfigManager` 触发
`REFS_INCREASE`。SHALL 按 J10 里程碑后续子批逐条实证收口，
SHALL NOT 靠改判据或扩基线放行。

### D5 实施结论（实测）

- 第 3 步 `declared=402 allowlist=13 violations=0`；第 14 步
  `refs=171 targets=57 allowlist=34 violations=0`；第 15 / 17 步零违规，
  第 4 步 `points=360 compliant=298`、第 18 步 `hits=0`，全 18 步 exit=0。
- 三处语义锁同步：`MessageHandlerManagerScopeContractTest` 计数锁 16 → 13；
  `BattleLayerContractTest` B 档 7 → 5、aligned 清单 5 → 8、
  D1 档改为锁定 `ProcessPojo`，并补 `throws Exception` 适配
  `scanSceneServerClasses()` 的受检异常。
- 全库 `mvnw.cmd -q test` exit=0，`openspec validate --changes --strict`
  与 `--specs` 通过（210 spec），5 个 `.proto` 与只读外部源码零改动。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：契约族与包路径作用域一致、依赖方向不变、
可达路径先行、无新文件主体。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。

## Context

当前 Java 侧 battle 内 ID 与「单位 → 所属战斗」的绑定，是围绕一个 C++ 不存在的进程级全局反查表搭建的：

- `UnitRegistry.UNIT_TO_SESSION`（`scene-server/.../battle/world/UnitRegistry.java:23`）是
  `static ConcurrentHashMap<Long, BattleSession>`，经 `BattleSession.getSessionByUnitId(...)`
  （`battle/manager/BattleSession.java:1898`）暴露，`src/main` 共 **52 处**调用。
- 为了让这张表的 key 全局唯一，`BattleRuntimeContext.composeObjGuid`
  （`battle/manager/BattleRuntimeContext.java:73`）给所有 battle 内 ID 打上 `battleId` 低 31 位的高位前缀：
  静态建筑 `(高位)|objIdx`（:88）、动态单位 `(高位)|(0x80000000|seq)`（:55）、effectId `(高位)|seq`（:122）。
- 因为高位必须对外隐藏，又派生出 `clientVisibleObjGuid()`（:113）在 `SightNotifyService` /
  `ActionStateSyncSystem` / `BattleUnitEventBridgeService` / `BattleService.java:627` /
  `BattleFinishRulesService.java:72` 逐出口剥离，以及 `FlyEffect.java:844`、`LeadingEffect.java:202`、
  `BuffManager.java:236` 的 `(int)(x & 0x7fffffffL)` 截断兜底。

C++ 原件的对应实现（`C:/lastWar/Server_2015021/cpp_lastwar`，只读参考）：

| 关注点 | C++ 实现 | 行号 |
|---|---|---|
| 单位持有战斗 | `CSSGameObject(..., CSSBattle* pBattle, CSSBattleMgr* pMgr)` + `GetCurBattle(){return m_pcBattle;}` | `SSGameObject.h:46/59/86` |
| 单位表 | per-battle `unordered_map<UINT64, CSSGameUnit*> m_cGameObjectMap` | `SSBattle.h:48/206` |
| 单位查找 | 先有 unit 再 `GetCurBattle()->GetGameUnitByGUID(...)`；guidIdx < 1 直接返回 NULL | `SSBattle.cpp:755`、`SSBattle_Scene.cpp:38` |
| 动态 objguid | `++m_n64ObjectID`，起点 = 配置常量 `MiniBattleObjNum`（现网 60） | `SSBattle.h:455`、`SSBattle.cpp:45`、`SSWorkThreadMgr.cpp:77`、`conf/SSKernel/SSKernelCfg.xml:16` |
| 静态 objguid | `sObjGUID = un64ObjIdx; if (sObjGUID < 1) sObjGUID = GenerateObjGUID();` | `SSBattle.cpp:1428-1432` |
| 效果实例 ID | 独立的 per-battle INT32 `++m_n32EffectID`（初值 0，INT_MAX 归零） | `SSBattle.cpp:61/866-870` |
| 查重语义 | `EnterBattle` 命中已存在 GUID 返回 `eEC_GameObjectAlreadyExist`，`AddNPC` 返回 NULL | `SSBattle_Scene.cpp:38-40` |

已核实的可行性事实（决定本设计的边界）：

1. 52 处 `getSessionByUnitId` **全部**是 `getSessionByUnitId(某个GameUnit.getObjectId())`，调用方手里本就有
   unit 对象；唯一以 long 入参的 `effect/LinkEffect.java:143` 亦指向同一个 caster，而 :61 已持有 session。
2. 单位查找一律走 `session.getUnit(guid)`（AI/robot 约 30 处），上行消息经 `battleId → session`
   （`handler/NotifyOBUserHandler.java:50`），**没有**任何路径需要「仅凭 objGuid 全局定位战斗」。
3. `src/main` 中**没有** `new Hero(` 实例化点（英雄目前由 `HeroRuntime` 承载，
   `battle/world/BattlePlayerRuntimeService.java:79`）；NPC 创建点 5 处：`BattleMapNpcManager.java:276`、
   `BattleSpawnSystem.java:434/741/781/813`、`SkillEffectFactory.java:325`。
4. `GameUnit` 当前不持有 session，靠 `findAttachedBattleSession()`（`GameUnit.java:2144-2156`）回表捞；
   构造签名（`GameUnit.java:827`）无 session 参数。

## Goals / Non-Goals

**Goals:**
- 让「单位 → 所属战斗」回到 C++ 的构造注入形态，删除进程级全局反查表及其所有调用点。
- 让 battle 内 ID（objguid / effectId）回到 C++ 的 per-battle 序号形态，删除 `battleId` 高位与所有出口转换。
- 顺带修复 C++ 在 1000 图（静态 objIdx 100~111 与从 61 起的动态计数段相交）导致兵线小兵注册失败、
  进而在开战 1~2 分钟后持续丢兵的缺陷。

**Non-Goals:**
- 不改造 `BattleSession` 的职责边界（本 change 只增删 ID/绑定机制，不新增业务逻辑，遵守
  `.codebuddy/rules/BattleSession拆分开发规则.md`）。
- 不调整任何 proto 字段宽度或消息结构（A8）；只改取值形态。
- 不实现英雄单位实体化（`new Hero` 缺失是另一条移植缺口，本 change 仅在 `Hero` 构造签名上预留注入位）。
- 不改 `UserNetRegistry` / Gate 路由等战斗外的 ID 体系。

## Decisions

**决策 1：`GameUnit` 构造注入 `BattleSession`，提供 `getSession()`；不做 setter、不做懒查。**
理由：与 C++ `CSSGameObject` 构造函数直接收 `CSSBattle*` 完全一致。构造注入还顺带消除现有缺陷——
`new NPC(...)` 之后、`registerUnit` 之前这段窗口期，`findAttachedBattleSession()` 目前返回 null。
替代方案（保留反查表改为后置 `setSession()`）被否：仍有空窗期，且保留静态全局态违反 A2。

**决策 2：objguid 起点做成配置项 `MiniBattleObjNum`，默认 112。**
理由：C++ 用同一机制（配置常量）保证「动态计数段起点 > 所有静态 objIdx」。三张图的 objIdx 上界分别为
26（1001/1002）与 111（1000）；C++ 取 60 只覆盖前两张，故 1000 图会与计数段相交并丢兵。
取 112（首个动态 GUID = 113）可覆盖全部配置。
替代方案 A（保留 `0x80000000` 分段）：能规避但属 Java 自造，且下发值变成大整数，被否。
替代方案 B（沿用 C++ 的 60）：会把 C++ 在 1000 图的丢兵缺陷一并移植，明确不做。

**决策 3：静态建筑继续用配置 `objIdx` 作 objGUID，删除 `clientVisibleObjGuid()`。**
理由：改完后内部值就是 C++ 原样（objIdx），对外无需再剥离高位；`SightNotifyService` 等出口直接取
`getObjectId()`，`staticObjIdxOf()` 掩码也随之删除。客户端侧既有约束不受影响：建筑实体仍按 objIdx 建
（`unity_lastwar/Assets/Scripts/JxBlGame.cs:286-289`，只读参考），与 C++ 一致。

**决策 4：effectId 独立计数器，per-battle INT32 递增，与 objguid 计数器分开，并照搬 C++ 的 INT_MAX 归零。**
理由：C++ 正是两个独立计数器（`m_n64ObjectID` vs `m_n32EffectID`）。改完后 `FlyEffect.allocProjectileId()`、
`LeadingEffect.calcModelUniqueId()`、`BuffManager` 的 `(int)(...)` 截断与 `nanoTime` 兜底全部删除，
下发值即 C++ 的 `++m_n32EffectID`。

**决策 5：`registerUnit` 的重复注册仍保持「覆盖 + error 日志」，不改为 C++ 的「直接失败」。**
理由：C++ 的 `eEC_GameObjectAlreadyExist` 语义会让任何 GUID 冲突直接丢单位（1000 图丢兵正是此路径）。
本次仅保留可观测性；是否完全对齐另开 change（属 A6 范畴的独立决策）。

**决策 6：分批落地，顺序为「先注入 → 再切调用点 → 最后改 ID 形态」。**
理由：前三批不改变 ID 取值，可各自独立跑测试；ID 形态放最后一批，把「客户端下发值变小」的联调冒烟
集中在一次验证。

**决策 7：严格按 C++——构造是唯一入口，不保留任何「第二次绑定」。**
理由：C++ 的 `m_pcBattle` 只在构造时赋值，全代码没有 setter 或注册期回填。
实施中曾为让 8 个失败测试通过而加过 `bindSessionIfAbsent`（`registerUnit` 兜底绑定），
用户明确否决：该兜底等于把「注册才有 session」的空窗期换皮保留，与本次目标相悖。
最终做法：删除兜底，改由测试显式注入——测试内部类（TestGameUnit / TestUnit）增加带 session 的构造，
失败用例中的 new Hero(...) / new TestGameUnit(...) 一律追加 session 参数。
生产侧 5 处创建点仍然全部构造注入，`battleSession` 保持 final。

## Risks / Trade-offs

- **[跨战斗 objguid 不再全局唯一]** → 与 C++ 同款代价，多场战斗会同时出现 113 号单位。
  缓解：battle 相关日志统一自带 `battleId=`（现有日志基本已带）；新增配置项在启动日志打印。
- **[对外下发 objguid 取值变小（大整数 → 113/114…）]** → 客户端按 GUID 建实体，理论上更贴近 C++，但需实测。
  缓解：最后一批改完后跑 all-in-one + robot 冒烟，重点看 GOAppear 是否重复建实体 / 找不到实体；
  出问题仅回滚该批（前三批不受影响）。
- **[52 处调用点改写量大，易漏改]** → 缓解：按目录分批，每批跑定向回归；以「无 `getSessionByUnitId`
  残留调用」作为完成标志（删除方法后编译期即暴露遗漏）。
- **[测试断言依赖现有大 GUID]** → 已知受影响：`BattleRuntimeContextObjGuidTest`、`StaticBuildingSpawnTest`、
  `AltarBornSoldierSpawnTest`、`BattleMapNpcManagerTest`、`SolderWaveSpawnTest`、`BattleFinishRulesServiceTest`。
  缓解：与生产代码同批改写，断言改为「battle 内唯一 + 大于 MiniBattleObjNum」而非依赖具体高位。
- **[`Hero` 未在 `src/main` 实例化]** → 缓解：签名一并改造保持一致，但 tasks 中不声称「英雄路径已验证」，
  改由英雄实体化的后续 change 覆盖。
- **[A7 评审检查项措辞失效]** → 本 change 后内部值 = 对外值，「剥离高位」检查项不再适用。
  缓解：同步修订 `openspec/architecture-principles.md`（约 162/214 行）与
  `.codebuddy/agents/architecture-reviewer.md` 的对应条目。

## Migration Plan

1. 代码分批落地（详见 `tasks.md`），每批跑定向回归；全批完成后跑 `mvn -pl scene-server test`。
2. 冒烟：all-in-one + robot-client 起一场战斗，核对 BATTLE_TICK 单位数、静态建筑数、兵线出兵，
   以及 GOAppear 的 objguid 取值。
3. 回滚：按批 revert（change 内每批独立提交），battle 是内存态、无持久化 ID，无需数据迁移。

## Open Questions

1. `MiniBattleObjNum` 放哪个配置载体：`application.yml` 还是 `map/` 下新增 XML？
   倾向 `application.yml`（对齐 C++ 的 `SSKernelCfg.xml`，属进程级配置而非地图配置），待确认。
2. 是否需要把 C++「EnterBattle 撞号直接失败」语义一并移植（决策 5），以及它会不会在祭坛兵 / 召唤物路径
   也造成丢单位？建议另开 change，本 change 保留覆盖语义并补日志。
3. `Hero` 实体化（补齐 `new Hero` 生产路径）是否紧接着做？它决定决策 1 在英雄路径上的真实收益。

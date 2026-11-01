## Context

Java 侧把「未指定英雄时的默认英雄」硬编码成常量 `DEFAULT_HERO_TYPE_ID = 10001`
（`BattleHeroTypeAssigner.java:37`）。C++ 原件不是常量，而是**按 mapId 从配置里取**。

C++ 事实（本轮考古，行号实测）：

| 事实 | 落点 |
|---|---|
| 配置源 | `conf/CSBattleMgr/SSGuideCfg/SS_userHero.xml`（当前仅 `mapid=1000` → `id=19999`） |
| 装载 | `CSSCfgMgr::LoadSSGuideUserHeroCfg()`（`SceneServer/SSBattleMgr/SSCfgMgrExt.cpp:1019-1065`），容器 `map<mapId, vector<INT32>>`（`SSCfgMgr.h:346`） |
| 取用 | `GetUserHeroIdByMapId(mapId)`（`SSCfgMgrExt.cpp:1073-1080`）只取 `tvec[0]`；**未配置返回 0** |
| 调用点 | `SSBattle.cpp:339`：`un32HeroTypeID < 1`（真实玩家未选英雄）时才回退 |
| 机器人 | 走 `RandomPickHero`，与地图默认英雄**不同源** |

**这解释了 proposal 里的【待确认】**：19999 不在机器人英雄池区间（10000~15000）内是**正常现象**，
因为它本来就是给真实玩家用的地图默认英雄，不是池里的英雄。

Java 现状：`BattleHeroTypeAssigner#assign` 把「真人未选」和「机器人」混在同一条池随机路径上，
池空时统一回退 10001；文档与注释又把 10001 称为「地图默认英雄」，措辞误导。

## Goals / Non-Goals

**Goals:**

- 引入按 mapId 的地图默认英雄配置源（对齐 C++）。
- 真实玩家未选英雄时优先用地图默认英雄；机器人仍走池随机（对齐 C++ 的分工）。
- 修正「10001 = 地图默认英雄」的误导措辞。

**Non-Goals:**

- 不要求 CS 补发 19999 的英雄单位配置（那是让 19999 真正可用的前置，独立议题）。
- 不改机器人池随机算法。
- 不改 `DEFAULT_HERO_TYPE_ID` 的取值（它仍在池不可用时兜底）。

## Decisions

**决策 1：新增 `UserHeroConfigManager`，照既有 `GuideHurtBuildConfigManager` 的 classpath XML 模式。**
Java 侧 `scene-server/src/main/resources/` 下已有 `CSBattleMgr/SSGuideCfg/SS_userHero.xml` 与
`guide/` 目录；本 change 在 `guide/SS_userHero.xml` 放一份与 C++ 原件一致的副本，
由 `UserHeroConfigManager` 装载，返回值语义与 C++ 完全一致（未配置 → 0）。

**决策 2：只有「该英雄在单位配置表里存在」时才使用地图默认英雄。**
这是本轮实施中被测试逼出来的关键约束：直接把 19999 分配下去会让英雄**建不出来**
（实测 `[BATTLE_BOOTSTRAP] register hero failed ... objGuid=0`），因为 Java 的英雄单位配置来自
CS 下发，当前不含 19999。加这道校验后：配置齐全时对齐 C++；不齐全时回退池随机 + warn，不引入回归。

**决策 3：`assign` 增加 mapId 参数，保留两参重载。**
生产调用点只有一处（`BattleService.java:894`），但测试有多处；保留重载可少改调用点，
同时让「没有地图信息」的场景（单测/回放）显式传 null 而不是隐式取 0。

**决策 4：注释与文档不再把 10001 称为「地图默认英雄」。**
它是「机器人池不可用时的兜底常量」，语义完全不同。

## Risks / Trade-offs

- **[风险] 19999 当前在 Java 侧实际不可用**（无单位配置）⇒ 地图默认英雄这条分支在现网等于空转：
  → 缓解：有校验兜底，不改变现有行为；本 change 的价值在于**把配置源与分工对齐就位**，
  等 CS 补发配置后自动生效。
- **[风险] `unitConfigManager.getHeroConfigByTypeId` 是新加的公开方法**：
  → 缓解：只读查询，无副作用；与既有 `getNpcConfigByTypeId` 对称。
- **[权衡] 增加了一个参数与一个配置类**：换来的是 C++ 语义对齐与误导措辞的清除。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「按 mapId 的地图默认英雄」 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增配置类与重载，不改既有分配主逻辑 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 不触及 | — |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | — |
| 9 | 无 `static INSTANCE`（A2） | 触及 | 配置类为 Spring bean（`@Component`），不手写单例 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 对齐 `SSCfgMgrExt.cpp:1019-1080` / `SSBattle.cpp:339`；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议不变 |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. 新增 `guide/SS_userHero.xml` 与 `UserHeroConfigManager`。
2. `UnitConfigManager` 加 `getHeroConfigByTypeId`。
3. `BattleHeroTypeAssigner`：注入配置、加 mapId 重载、真人未选时先取地图默认英雄（校验存在性）。
4. 生产调用点传 `battle.getMapId()`；修正注释措辞。
5. 新增测试；全模块回归；归档。
6. 回滚：回退 commit 即可；无数据迁移。

## Open Questions

- 是否要让 CS 把 19999 的英雄单位配置一并下发？只有它下发后，地图默认英雄这条分支才会真正生效。
- `SS_userHero.xml` 里 `hero` 名字（Jinglingnan_6）在 Java 侧是否需要用于日志/校验？当前只取 `id`。

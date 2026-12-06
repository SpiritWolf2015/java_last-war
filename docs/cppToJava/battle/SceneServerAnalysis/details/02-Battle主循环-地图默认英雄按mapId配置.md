# 02-Battle主循环-地图默认英雄按 mapId 配置

> 沉淀时间：2026-11-01。关联 openspec change `align-default-hero-id-with-cpp`（**已实施**，commit `e5bcbf4e`）。
> 所有 C++ / Java 行号均 `grep -n` 实测；检索范围排除 `CommonCPlus/` 与 `ThirdFunc/`。
> C++ 外部源码绝对路径：`C:/lastWar/Server_2015021/cpp_lastwar/`。

---

## 1. 背景与范围

**要回答的问题**：C++ 里「真实玩家没有选英雄时用的那个英雄」到底是**硬编码常量**还是**按地图配置**？如果是配置，配置源在哪、谁装载、谁取用、什么条件下生效、和机器人英雄池是什么关系？

起因是 Java 侧 `BattleHeroTypeAssigner` 把未指定英雄的兜底写成了常量 `DEFAULT_HERO_TYPE_ID = 10001`，
而 C++ 原件按 `mapId` 从 `SS_userHero.xml` 里取（`mapid=1000 → id=19999`），且 19999 **不在**机器人英雄池区间内。
本轮把这条链完整考古一遍，并记录 Java 实施落点与被迫加上的约束。

**本文覆盖**：

- C++ 配置源 / 装载 / 取用 / 唯一调用点的完整链路与行号
- 「真人与机器人不同源」这一分工的源码证据（解答 proposal 的【待确认】）
- Java 侧实施落点与**两处刻意差异**
- 让 19999 真正生效的前置依赖

**本文不覆盖**：

- `RandomPickHero` 的随机算法细节（见 `06-AI` 系列）
- 英雄单位配置（`SHeroCfg`）本身的二进制布局与 CS→SS 下发编码（见 `05-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md` / `01-消息与线程模型-CS到SS配置下发payload编码与msgpack化.md`）
- 出生点计算（`getHeroBornCfg`，`SSBattle.cpp:345`）

---

## 2. 结论摘要

1. **C++ 的「默认英雄」不是常量，是按 mapId 的配置**：`SS_userHero.xml` → `m_GuideUserHeroCfg` → `GetUserHeroIdByMapId(mapId)`。
   容器是 `map<INT32 /*mapId*/, vector<INT32>>`，取用时**只取 `tvec[0]`**。
2. **未配置返回 0**（`SSCfgMgrExt.cpp:1081`），0 同时也是 C++ 的「无英雄」哨兵，调用点用 `< 1` 判断，语义自洽。
3. **全库唯一调用点是 `SSBattle.cpp:339`**，生效条件 `heroTypeId < 1`，位于 `CSSBattle::CheckLoadingTimeOut`（`SSBattle.cpp:299`）的英雄创建循环里。
4. **真人与机器人不同源**：机器人走 `RandomPickHero` → `GetRobotUseHeroVec()`，池由 `AddHeroCfg` 按 `eOT ∈ [10000, 15000)` 筛出（`SSCfgMgr.cpp:302`）；
   ⇒ **19999 不在机器人池区间内是正常现象，不是缺陷**（这解答了 proposal 的【待确认】）。
5. **C++ 没有「单位配置存在性」校验**：取到就直接 `AddHero`，建不出来只 `Assert(false && "AddHero Failed")`（`SSBattle.cpp:384-387`）。
   Java 侧**刻意加了这道校验**，因为 Java 的英雄单位配置来自 CS 下发、当前不含 19999。
6. **因此地图默认英雄这条分支当前在现网等于空转**：只有等 **CS 把 19999 的英雄单位配置一并下发**（`OnMsgFromCS_NotifyHeroCfgList`，
   C++ `SSCfgMgr.cpp:1039-1050`）后才会真正生效。该前置已登记为 change 的 Open Question。
7. `DEFAULT_HERO_TYPE_ID = 10001` 保留，但语义收敛为「**机器人池不可用时的兜底常量**」，不再称为「地图默认英雄」。

---

## 3. 关键类与职责

### C++ 侧

| 类 / 结构 | 职责 |
|---|---|
| `CSSCfgMgr`（单例，`GetSSCfgInstance()`） | SS 侧配置总控。既管 CS 下发的全局表，也管 SS 本地 XML 装载（`SSCfgMgrExt.cpp` 是它的扩展实现文件） |
| `m_GuideUserHeroCfg`（`SSCfgMgr.h:346`） | `map<mapId, vector<INT32>>`，地图默认英雄容器。声明与读写方法分别在 `SSCfgMgr.h:346`/`:352`/`:363` |
| `CSSBattle::CheckLoadingTimeOut`（`SSBattle.cpp:299`） | 加载超时推进；全员连上后（`bIfAllPlayerConnect`，`:320`）为所有非 `IfNoGameUnit` 座位建英雄 |
| `CSSBattle::RandomPickHero`（`SSBattle.cpp:177-202`） | 随机选英雄；入参池为空/null 时退化到机器人池 `:180-183` |
| `m_robotChooseHeroVec`（`SSCfgMgr.h:165`，getter `:130`） | 机器人可选英雄池；**唯一写入点**是 `AddHeroCfg` 的区间过滤（`SSCfgMgr.cpp:300-304`） |

### Java 侧

| 类 | 职责 |
|---|---|
| `UserHeroConfigManager`（`config/UserHeroConfigManager.java:31`，`@Component` `:30`） | classpath XML 装载 + `getUserHeroIdByMapId`（`:47`），对齐 C++ 装载/取用两个函数 |
| `UnitConfigManager#getHeroConfigByTypeId`（`:357`） | 新增，与既有 `getNpcConfigByTypeId`（`:364`）对称；供「配置存在才采用」的校验使用 |
| `BattleHeroTypeAssigner`（`battle/entry/BattleHeroTypeAssigner.java:32`） | 座位英雄分配；新增 `assign(seed, users, mapId)`（`:77`），两参版（`:65`）委托它 |
| `BattleService`（`:894-896`） | 唯一生产调用点，传入 `battle.getMapId()` |

---

## 4. 核心函数与调用链

### 4.1 装载链（进程启动期，一次）

```
CSSCfgMgr 初始化
  └─ SSCfgMgr.cpp:72                      LoadSSGuideUserHeroCfg();
       └─ SSCfgMgrExt.cpp:1019-1072       CSSCfgMgr::LoadSSGuideUserHeroCfg()
            ├─ :1022                      cfg = "CSBattleMgr/SSGuideCfg/SS_userHero.xml"
            ├─ :1024-1025                 TiXmlDocument doc(cfg); doc.LoadFile()
            ├─ :1028                      userhero -> info 迭代（FirstChild("userhero").FirstChild("info")）
            ├─ :1031                      mapId = atoi(info["mapid"])
            ├─ :1034                      取 <id> 文本（无空指针保护）
            ├─ :1037-1045                 含 "," 时按逗号 split 成多值
            ├─ :1046-1049                 不含 "," 时单值入 vec
            ├─ :1051-1058                 同 mapId 已存在 → push_back 合并
            ├─ :1059-1062                 否则 m_GuideUserHeroCfg[mapId] = vec
            └─ :1069                      文件缺失 → ELOG(LOG_ERROR)，容器保持空
                                          （:1071 恒返回 eNormal，装载失败不阻断启动）
```

### 4.2 取用链（战斗内，每座位一次）

```
CSSBattle::CheckLoadingTimeOut(...)                 SSBattle.cpp:299
  └─ :320  bIfAllPlayerConnect == false → return
  └─ :326-331  遍历 c_un32MaxUserInBattle，IfNoGameUnit() 的座位 continue
  └─ :335  INT32 heroTypeId = m_asBattleUserInfo[i].un32HeroTypeID;
  └─ :337  if (heroTypeId < 1)
  └─ :339      heroTypeId = CSSCfgMgr::GetSSCfgInstance().GetUserHeroIdByMapId(this->GetBattleMapId());
                 └─ SSCfgMgrExt.cpp:1073-1082
                      ├─ :1075-1076   find(mapId)；命中
                      ├─ :1079        return tvec[0];      ← 只取首个
                      └─ :1081        return 0;            ← 未配置
  └─ :344-350  getHeroBornCfg(mapId, camp, shbp)；失败 ELOG + break
  └─ :373-383  ifAI ? AddHero(..., TRUE) : AddHero(..., piUser, piUser->GetGUID(), ...)
  └─ :384-387  pcHero == NULL → Assert(false && "AddHero Failed") + break
```

`GetBattleMapId()` 定义：`SSBattle.h:244`（`return m_un32MapID;`）。

### 4.3 机器人侧（**与 4.2 不同源**）

```
CSSBattle::CheckSelectHeroTimeout(...)              SSBattle.cpp:204-283
  └─ :266  bIfHeroChoosed == FALSE 的座位
  └─ :269  un32HeroTypeID == 0
  └─ :271-273  RandomPickHero(ifAI ? NULL : piUser->GetCanUseHeroList(), grpID, 0)
                 └─ :180-183  pPickHeroVec 为空 → GetRobotUseHeroVec()（SSCfgMgr.h:130）
                 └─ :184-199  同阵营已占用 / exceptID 去重
                 └─ :200-201  dis(0, canChooseVec.size()-1)；return canChooseVec[dis]
  └─ :275  bIfHeroChoosed = TRUE

机器人池的构建（唯一写入点）：
  SSCfgMgr.cpp:1039-1050  OnMsgFromCS_NotifyHeroCfgList（CS 下发）
     └─ :1047  AddHeroCfg(sTempCfg)
          └─ :302  if (eOT >= 10000 && eOT < 15000) m_robotChooseHeroVec.push_back(eOT);
```

---

## 5. 算法语义 / 技术细节

### 5.1 配置语义

- 一个 `<info mapid="...">` 条目可以配**多个** id（逗号分隔），装载后存成 `vector<INT32>`；
  同一 `mapid` 出现多条 `<info>` 时**追加合并**（`SSCfgMgrExt.cpp:1051-1058`）。
- 但消费侧 `GetUserHeroIdByMapId` **只读 `tvec[0]`**（`:1079`）⇒ 多值目前**没有任何 C++ 消费点**，
  属「配置结构支持、实际只用首值」。Java `UserHeroConfigManager#getUserHeroIdByMapId` 同样只取首值，行为一致。
- 未配置 / `mapId` 非法 → 0。Java 侧额外把 `mapId == null || mapId <= 0` 也收敛为 0（C++ 是 `INT32`，无 null 概念）。

### 5.2 生效条件的两层含义

`heroTypeId < 1`（`SSBattle.cpp:337`）包含两种情形：

1. 真人**从未选过**英雄（`un32HeroTypeID` 初值 0）；
2. 选过但值非法。

但注意 `CheckSelectHeroTimeout`（`:204-283`）在进入 `CheckLoadingTimeOut` 之前，
已经给所有 `bIfHeroChoosed == FALSE && un32HeroTypeID == 0` 的座位填过 `RandomPickHero`（`:271`）并置 `bIfHeroChoosed = TRUE`（`:275`）。
⇒ **`:339` 是第二道兜底**，正常情况下真人座位到这里已经是非 0 值（见 §10【待确认】第 1 条）。

### 5.3 19999 与机器人池区间的关系（解答 proposal【待确认】）

| 项 | C++ 事实 |
|---|---|
| 机器人池区间 | `eOT >= 10000 && eOT < 15000`（`SSCfgMgr.cpp:302`） |
| 地图默认英雄取值 | 19999（`SS_userHero.xml:5`） |
| 二者是否同源 | **否**。池由 `AddHeroCfg` 按区间筛出；地图默认英雄来自独立 XML |

⇒ 19999 > 15000 **属正常**，因为它本就是「给真实玩家的固定兜底英雄」，不需要具备「可被机器人随机选中」的资格。
Java 侧不应把「地图默认英雄必须在池内」当成约束（那会把 C++ 的配置语义倒推成缺陷）。

### 5.4 英雄单位配置的来源（关键前置）

C++ 的英雄单位配置 `SHeroCfg` 由 **CS 通过 `NotifyHeroCfgList` 下发**，
`OnMsgFromCS_NotifyHeroCfgList`（`SSCfgMgr.cpp:1039-1050`）逐条 `memcpy` 回读后 `AddHeroCfg`（`:1047`）。
Java 侧同样依赖 CS 下发（`UnitConfigManager#registerHeroConfig` `:306`；CS 侧写入 `:584`）。
⇒ **19999 在 Java 侧能不能建出英雄，不取决于 SS，而取决于 CS 有没有下发它的 `SHeroCfg`。**

---

## 6. 为什么这样设计

- **为什么不是常量**：不同地图可能需要不同的兜底英雄（引导图 vs 常规图）。常量会让「换图」与「换默认英雄」两件事互相牵连。
- **为什么与机器人池分开**：机器人要**多样性**（池内随机、同阵营去重，`SSBattle.cpp:184-199`）；
  真人兜底要**确定性**（地图固定），否则同一张图每次开局看到的英雄都不一样，引导/教学流程无法写死。
- **为什么只取 `tvec[0]`**：可推断为配置结构先按「一图多候选」预留，而当前玩法只需要一个固定值。
- **为什么 Java 加了「单位配置存在才采用」**：这是被实测逼出来的（见 §7 坑点 3），
  不是为了对齐 C++（C++ 无此校验），而是为了**不让 Java 因为配置缺失而开不出局**。

---

## 7. 优点 / 局限 / 坑点

1. **坑（C++ 侧，不要照抄）**：`LoadSSGuideUserHeroCfg` 的
   `father->FirstChildElement("id")->ToElement()`（`SSCfgMgrExt.cpp:1034`）**无空指针保护**，
   缺 `<id>` 子节点会直接崩。Java `UserHeroConfigManager#childText` 返回空串 → `parseInt` 得 0 → `register` 里 `heroTypeId <= 0` 丢弃，属刻意差异。
2. **坑（C++ 侧，不要照抄）**：`RandomPickHero` 在候选池为空时执行
   `std::uniform_int_distribution<int> dis(0, canChooseVec.size() - 1)`，即 `dis(0, -1)`（`SSBattle.cpp:200-201`），属**未定义行为**。
   Java `BattleHeroTypeAssigner` 有池空兜底（`DEFAULT_HERO_TYPE_ID` + warn），不照抄。
3. **坑（Java 侧，当前最大局限）**：直接把 19999 分配下去会让英雄**建不出来**
   （实测 `[BATTLE_BOOTSTRAP] register hero failed ... objGuid=0`），因为 Java 的英雄单位配置来自 CS 下发、当前不含 19999。
   ⇒ 加校验后：配置齐全时对齐 C++；不齐全时回退机器人池 + `warn`，不引入回归。
   ⇒ **副作用：该分支在现网恒空转**，本 change 的价值在于把配置源与分工对齐就位，等 CS 补发后自动生效。
4. **坑（措辞）**：`DEFAULT_HERO_TYPE_ID = 10001` 曾被注释/文档称为「地图默认英雄」，
   会引导后来者以为已按地图实现。现注释已改为「机器人池不可用时的兜底常量」（`BattleHeroTypeAssigner.java:38-43`）。
5. **局限**：`GetUserHeroIdByMapId` 的返回 0 同时表示「未配置」与「无英雄」，调用方无法区分；
   对当前唯一调用点无影响（两者都走「继续用 0 → 后面 AddHero 失败」的路径）。

---

## 8. Java 迁移提示

### 8.1 已对齐（语义一致）

| C++ | Java | 说明 |
|---|---|---|
| `LoadSSGuideUserHeroCfg()`（`SSCfgMgrExt.cpp:1019-1072`） | `UserHeroConfigManager` 构造 → `loadFromClasspathXml("guide/SS_userHero.xml")`（`:67`） | 配置内容一致（`mapid=1000 → 19999`） |
| `GetUserHeroIdByMapId()`（`:1073-1082`）只取首值、未配置返回 0 | `getUserHeroIdByMapId(Integer)`（`:47`） | 含 `null / <=0` → 0 的额外收敛 |
| 调用点条件 `heroTypeId < 1`（`SSBattle.cpp:337`） | `chosen == null \|\| chosen <= 0` 之后才进入地图默认分支（`BattleHeroTypeAssigner.java:105-113`） | 真人自选优先并占坑 |
| 机器人不占用地图默认英雄（C++ 走 `RandomPickHero`） | `if (!Boolean.TRUE.equals(user.getIsAI()))`（`:113`）才走该分支 | 对齐分工 |

### 8.2 刻意差异（不照抄 C++）

| # | 差异 | 理由 |
|---|---|---|
| 1 | **「单位配置存在才采用」校验**（`resolveMapDefaultHero` `:169`，warn `:178`） | C++ 无此校验，靠 `Assert` 兜底；Java 配置来自 CS 下发、可能缺项，照抄会开不出局 |
| 2 | `assign(seed, users, mapId)` 三参重载（`:77`），两参版委托（`:65`） | 让「没有地图信息」的场景（单测/回放）显式传 `null` 而非隐式 0 |
| 3 | `<id>` 缺失不崩、配成 0 直接丢弃 | C++ `SSCfgMgrExt.cpp:1034` 无空指针保护 |
| 4 | 池空仍可用 `DEFAULT_HERO_TYPE_ID` 兜底 | C++ `RandomPickHero` 空池是 UB |

### 8.3 待补（依赖外部）

- **CS 补发 19999 的英雄单位配置**：只有它下发后，地图默认英雄分支才真正生效。已登记为 change 的 Open Question。
- 若将来 CS 侧也支持「一图多候选英雄」，需重新评估 `tvec[0]` 的只读首值语义。

### 8.4 回归

- `BattleHeroTypeAssignerMapDefaultTest`（4 用例）：配置装载 `:23` / 真人用地图默认英雄 `:32` / 无单位配置回退池 `:50` / 机器人不占用 `:67`
- 既有 `BattleHeroTypeAssignerTest`、`BattleServiceHeroVarietyBootstrapTest` 已适配新构造器
- 全模块 `mvn test` 通过（scene-server 1021、central-server 130）

---

## 9. 源码定位

### C++（只读，绝对路径）

| 内容 | 位置 |
|---|---|
| 配置源 | `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/SSGuideCfg/SS_userHero.xml:1-7`（`info` `:3`、`hero` = Jinglingnan_6 `:4`、`id` = 19999 `:5`） |
| 装载 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgrExt.cpp:1019-1072` |
| 调用点（装载） | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgr.cpp:72` |
| 容器 / 声明 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgr.h:346`（容器）`:352`（Load）`:363`（Get） |
| 取用 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgrExt.cpp:1073-1082` |
| 唯一调用点 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:339`（条件 `:337`，所在函数 `CheckLoadingTimeOut` `:299`） |
| 机器人随机 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:177-202`（调用 `:226`/`:271`，选择阶段 `:204-283`） |
| 机器人池构建 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgr.cpp:300-304`（区间 `:302`），getter `SSCfgMgr.h:130`，成员 `:165` |
| 英雄配置来源 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgr.cpp:1039-1050`（`AddHeroCfg` `:1047`） |
| `GetBattleMapId` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h:244` |

### Java

| 内容 | 位置 |
|---|---|
| 配置副本 | `scene-server/src/main/resources/guide/SS_userHero.xml` |
| 配置管理 | `scene-server/src/main/java/.../config/UserHeroConfigManager.java:31`（`@Component` `:30`、查询 `:47`、注册 `:59`、装载 `:67`） |
| 单位配置查询 | `scene-server/src/main/java/.../config/UnitConfigManager.java:357`（`getHeroConfigByTypeId`），对称方法 `:364` |
| 分配器 | `scene-server/src/main/java/.../battle/entry/BattleHeroTypeAssigner.java:32`（常量 `:43`、三参 `assign` `:77`、AI 跳过 `:113`、`resolveMapDefaultHero` `:169`） |
| 生产调用点 | `scene-server/src/main/java/.../battle/service/BattleService.java:894-896` |
| 测试 | `scene-server/src/test/java/.../battle/entry/BattleHeroTypeAssignerMapDefaultTest.java:23`/`:32`/`:50`/`:67` |

---

## 10. 【待确认】

1. **C++ `SSBattle.cpp:339` 在实战是否真的可达？**
   `CheckSelectHeroTimeout`（`:204-283`）已给 `un32HeroTypeID == 0` 的非 AI 座位填过 `RandomPickHero`（`:271`）并置 `bIfHeroChoosed = TRUE`（`:275`），
   故进入 `CheckLoadingTimeOut` 时真人座位通常已非 0。**可推断** `:339` 只在 `RandomPickHero` 返回 0（候选池空 → `dis(0,-1)` UB）等异常下才生效。
   **本轮未见日志/联调实证**，未做断言。
2. **是否要让 CS 把 19999 的英雄单位配置一并下发？**（change 的 Open Question）
   在它下发前，地图默认英雄分支在现网恒空转。
3. **XML 里的 `hero` 名字（Jinglingnan_6）在 Java 侧是否需要？**
   当前只取 `<id>`，hero 名未使用；是否用于日志/校验待定。
4. **一图多候选英雄（逗号分隔 / 多条 info 合并）是否需要？**
   C++ 容器支持但**无消费点**证明多值被用到，Java 目前也只取首值。若后续要做「地图英雄池」需重新确认。
5. **Java 的 `Boolean.TRUE.equals(user.getIsAI())` 与 C++ `ifAI` 的等价性**未做跨端实证
   （本轮未检索 `BattleUserInfo.isAI` 的写入链）。

---

## 11. 越界发现（本轮仅报告，未动手改代码）

1. **同一份 C++ 配置在 Java 侧现在有两份副本 + 两个装载器**：
   `scene-server/src/main/resources/CSBattleMgr/SSGuideCfg/SS_userHero.xml` **早已存在**，
   且 `SsLocalCfgManager.java:49` 已把它装载成通用表 `SS_userHero`；本 change 又新增 `guide/SS_userHero.xml`（内容等价、排版不同），
   由新的 `UserHeroConfigManager` 装载。该通用表当前**无生产消费点**（只有 `SsLocalCfgManagerTest.java:44` 断言非空）。
   ⇒ 后续改这份配置要改两处，存在双真值源风险。
   注：`guide/` 副本并非本 change 新引入的不一致——`GuideHurtBuildConfigManager` 加载 `guide/SS_BuildBeHurt.xml`、
   `GuideBornNpcConfigManager` 加载 `guide/SS_bornnpc.xml`，与 `SsLocalCfgManager` 的 `CSBattleMgr/SSGuideCfg/*` 并存是**既有模式**，
   本 change 只是延续该模式。是否收敛请主 agent 决定。
2. （见 §7 坑点 2）C++ `RandomPickHero` 空池 UB（`SSBattle.cpp:200-201`），Java 已有兜底，属刻意差异，不照抄。
3. （见 §7 坑点 1）C++ `SSCfgMgrExt.cpp:1034` 无空指针保护，Java 已规避。

---

## 12. 补充结论（2026-12-06）：`BattleHeroTypeAssigner` 装配接线与英雄差异化生效

> 关联 openspec change `fix-battle-hero-phase-and-movement` 批次 A（#3，已完成 A/B/C 三批、活动待归档）。
> 本节为文末追加小节，遵守只增不改：§1~§11 原文一律不动、不重编号。
> C++ 语义源仍是 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:179-204`
> 的 `RandomPickHero`（池来自 `CSSCfgMgr::...GetRobotUseHeroVec()` `:184`）与 `AddHeroCfg` 按
> `eOT ∈ [10000, 15000)` 筛池（`SSCfgMgr.cpp:302`，见本文 §4）；本轮**无 C++ 语义变更**，
> 是 Java 侧装配接线缺口修复。细节与三块对齐状态见
> `02-Battle主循环-AI选英雄阶段随机延时与广播.md`、`08-Java迁移代码对照表.md` §35。

### 12.1 缺口（用户现象 #3「两个 AI 队友英雄一样」）

`BattleHeroTypeAssigner` 已实现「真人 `characterTypeId>0` 占坑 + 机器人从
`UnitConfigManager.getRobotChooseHeroList()` 池随机不重复取、池空/不足回退 10001」，
`SceneRuntimeConfiguration.battleHeroTypeAssigner(...)` 也有工厂方法，但
`SceneRuntimeBootstrap` 从未调用它，`SceneServiceConfiguration.battleService(...)` 的
工厂签名不含该参数 ⇒ `BattleService.heroTypeAssigner` 恒 null，
`resolveAssignedHeroTypeId` 全部回退 `DEFAULT_HERO_TYPE_ID=10001`。
立项实测：`[BATTLE_BOOTSTRAP] hero: ... heroTypeId=10001` ×5（AI），真人 10002；
`Initialized Hero: userId=90000000X, heroId=10001`。

### 12.2 修复落点（编译期 DI 图 / 显式工厂接线，SHALL NOT setter 桥接或容器反查）

```
SceneRuntimeBootstrap.java:180  var battleHeroTypeAssigner = runtimeConfig.battleHeroTypeAssigner(
                                    unitConfigManager, userHeroConfigManager)
  → SceneRuntimeConfiguration.battleHeroTypeAssigner(...) :32-34  new BattleHeroTypeAssigner(...)
  → SceneRuntimeBootstrap.java:184  传入 SceneServiceConfiguration.battleService(...)（:60 增参数）
  → SceneServiceConfiguration.java:66 传给 BattleService 构造器
  → BattleService.java:98/:104  5 参构造器赋值 heroTypeAssigner
  → BattleService.java:959-960  heroTypeAssigner.assign(seed, sortedUsers, mapId)
  → applyAssignedHeroTypeIds(...) 回写座位（见 02-Battle主循环-AI座位英雄类型回写与重连一致性.md）
```

不改 `BattleHeroTypeAssigner` 本身、不改 `resolveAssignedHeroTypeId` 的兜底语义，
不改 proto / 线格式 / `ServerConfig.xml`。

### 12.3 与选英雄阶段的分工（容易误判）

- 阶段级 `AiHeroSelectTickSystem.pickHero` **只排除已最终锁定的英雄**（试选临时值不占坑），
  广播 28/21 供客户端 UI 观察 AI 操作；
- **6 座最终互异由 `BattleHeroTypeAssigner` 在出场 bootstrap 保证**（真人占坑、机器人池不重复取）；
- 两者共用 `UnitConfigManager.getRobotChooseHeroList()` 池，但 SHALL NOT 合并去重口径、
  SHALL NOT 在阶段级重复实现一套全局去重。

### 12.4 回归与口径

- `BattleHeroTypeAssignerWiringTest`（3 例）+ 真红：工厂传 null → `Failures: 1`；
  `SceneConstructorInjectionTest` 锁定构造注入形状；定向 17 例全绿；
  shape/size/hygiene 门禁 `scanned=1293 violations=0`。
- **§10.2 不销项**：本轮解决的是「分配器未装配」，不是「CS 是否下发 19999 英雄单位配置」；
  该 Open Question（地图默认英雄分支在现网恒空转）仍按原文留待后续 change。
- **【待确认】**：Unity 真机「AI 队友英雄各不相同」未做端到端复验，本轮以定向测试 +
  全量回归 + 运行日志实证替代，SHALL NOT 写成「真机联调已通过」。
- 越界发现：本轮仅文档回写，`git status --short` 为干净工作树；Java 生产调用点由全库 grep
  实证存在（`BattleHeroTypeAssigner` 5 处，含 bootstrap / config / service / tick system）。

> 同步登记：`details/00-索引与写作约定.md`「移植结论沉淀（2026-12-06）」、
> `08-Java迁移代码对照表.md` §35.2、`02-C++战斗状态机与Battle生命周期.md` §16。

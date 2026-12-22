# Design：引导战专属结算奖励（F3）

## Context

见 `proposal.md`「Why」、评估 change `audit-newbie-guide-battle-flow/design.md` 的 G4 / F 节，
以及已归档的 F1 `openspec/changes/archive/2026-12-22-port-cpp-newbie-guide-progress/`、
F2 `openspec/changes/archive/2026-12-22-port-cpp-guide-step-completion/`。

- 结算主链：`handler/FinishBattleCommand.java` → `BattleManager.completeBattleFromSceneResult`
  （`battle/BattleManager.java:252-291`）→ `BattleSettlementService.settleBattle`
  （`battle/BattleSettlementService.java:45-90`）。整条链已在 `FinishBattleCommand` 的
  `run()` 内（全局 actor owner 线程），F3 SHALL NOT 新增线程边界或命令类。
- `Battle` 模型有 `getBattleType()`（`battle/model/Battle.java:73`）、`getMapId()`（`:142`）、
  `getPlayers()`（`:165`），足以对齐 C++ `GetBattleType()` / `GetBattleMapId()` / `GetUserMap()`。
- 泛型结算 `BattleSettlementService` 含 `applyOutcome` / `applyAggregates` /
  `calculateBattleReward` / `applyReward` / `dispatchQuestProgress` / `dispatchAchievements`，
  对应 C++ `CCSBattle::CaculateResult` 的战绩与成就分发；`CCSGuideBattle::CaculateResult`
  **不调用**基类版本（注释「战斗结束，给予奖励，不需要结算界面」）。
- 用户资源：`user/model/User.java` 有 `addExp` / `addGold` / `addGems`（`:171-188`）、
  `UserStatusService.updateUserInfo`（`:820`）、`resolveNsidByUserId`（`:742`）。
- 英雄：`hero/UserHeroRepository.java`（`CrudRepository<UserHero, Long>`）、
  `hero/UserHero.java`（`@Data`，`PERSIST_TIME_ALWAYS=-1`）可对齐 C++ `AddHero(heroid, true)`。
- 下发：`service/GuideBattleCreationService.java:291-296` 的 legacy 分支用
  `centralServerConnector.getConnectionManager().trySendMsg(ConnectionServerType.SCENE_SERVER, ...)`；
  `CSToGS.OrderPostToGC`(24581) 是 CS→GS 方向，`ConnectionServerType.GATE_SERVER` 可用。
  F1/F2 的 `GuideLoginService` / `GuideStepCompService` 用 `gateCtx.channel()` 发 24581，
  但 `FinishBattleCommand` 的 ctx 是 SS→CS 连接，SHALL NOT 拿它当 GS 连接。
- 配置读取：`common/config/cs/CfgXml.java` 的 `loadRoot` / `children` / `attrIntOf` / `intOf`；
  F1 `config/cs/DevUnlockCfgManager.java` 是 `ProcessDao` 型配置管理器先例。
- 进度复用：F1 `GuideStepDao`（`appendTask` / `completedTaskIds` / `isGuideEnd` / `flushChanged`）、
  `DevUnlockCfgManager.isSkipGuide()`；F1 `GuideLoginService.postCurrentGuideSteps` 的 300
  组包形态可作参照，但因其依赖 `gateCtx`，F3 SHALL 自己组包（见 D4）。

## Goals / Non-Goals

**Goals:**

1. 按 C++ 完整复刻 G4：按 battleType 分流、`CS_Award.xml` 配置、逐项奖励与 302 下发、
   taskId 推进与 300 重下发、重复保护、资源与进度落库。
2. 新增运行态 SHALL 归属全局 actor 单线程，SHALL NOT 扩 `thread_ownership_allowlist.txt`；
   新 `.java` SHALL 满足 A10 与 J1–J9，业务后缀类声明恰好一个层次契约。
3. 每条 spec scenario 有具名测试或语义锁，真红可复现；归档前按 token=`cs` 回写知识库。

**Non-Goals:**

- SHALL NOT 改 `.proto`、SHALL NOT 动 F1/F2 已归档主 spec 的既有 9 个 requirement，
  SHALL NOT 代勾 `cs-guide-battle-creation-entry` S6【待确认】。
- SHALL NOT 补结束回大厅（F4）、死协议销项（F5）、`NotifySSGuideBattleEnd`(16434)、
  `GuideJumpToHall`(16407)、`AskUpdateGuideStep`(8225) 空实现。
- SHALL NOT 照抄 Java 侧无等价仓储的 `runeid` / `skinid` 分支（`CS_Award.xml` 原件值恒 0），
  SHALL NOT 自造 `SynCurGold` / `SynCurDiamond` / `SynUserLvInfo` 的资源同步下发
  （Java 侧无消费点），统一留【待确认】。
- SHALL NOT 重构 `BattleSettlementService` 泛型主链或 `FinishBattleCommand` 的响应时序。

## Decisions

### D1 F3 边界：只补 G4，无 Java 等价的分支留【待确认】

- **决定**：`runeid` / `skinid` 在 C++ `CaculateResult` 有分支，但 `CS_Award.xml` 原件值恒 0
  且 Java 侧无符文 / 皮肤仓储；`SynCurGold` / `SynCurDiamond` / `SynUserLvInfo` 在 Java 侧
  无对应消息与消费点。这些 SHALL 在 design 与知识库登记为【待确认】，SHALL NOT 自造实现。
- **理由**：A6 完整复刻且无死代码；记忆中「C++ 字段是否移植以 C++ 使用点为准」——
  配置恒 0 的分支不构成有效使用点。
- **备选（否决）**：为凑齐 7 个字段自造 `GuideRuneRepository` 等。属 Java 自造全局结构，
  违反「移植不得自造 C++ 没有的全局结构」。

### D2 分流点：泛型结算入口按 battleType 早返回

- **决定**：`BattleSettlementService.settleBattle` 开头：
  `battle.getBattleType() == BattleType.Guide1` 且引导结算服务已注入时，
  SHALL 直接委托 `GuideBattleSettlementService.settleGuideBattle(battle, finishBattle)`
  并返回其人数；新增 `configureGuideSettlement(...)` 注入，既有 `configure(...)` 签名不变。
- **理由**：C++ `CCSBattle::OnFinish` 的 `CaculateResult` 是虚调用（`CSBattle.cpp:296`），
  Guide1 战斗由 `CCSGuideBattle` 覆写；Java 侧用类型分流等价，且改动面最小
  （不动 `FinishBattleCommand` / `BattleManager` / 响应时序）。
- **备选（否决）**：改 `FinishBattleCommand` 传 battleType 并分流。会扩大命令签名与
  `BattleManager` 改动面，且把业务策略塞进命令通道。

### D3 配置：独立 `CS_Award.xml` + `GuideAwardCfgManager`

- **决定**：新增资源 `central-server/src/main/resources/CSBattleMgr/CS_Award.xml`
  （逐字对齐 `cpp_lastwar/conf/CSBattleMgr/CS_Award.xml`）；新增
  `config/cs/GuideAwardCfg.java`（`ProcessPojo`，Lombok `@Getter`/`@Setter` 纯数据，
  字段 `taskId` / `gold` / `diamond` / `heroid` / `runeid` / `skinid` / `exp`）与
  `config/cs/GuideAwardCfgManager.java`（`ProcessDao`，`CfgXml.loadRoot` +
  `children(root,"info")` + `attrIntOf(info,"mapid",0)` + `intOf(info, ...)`）；
  `getGuideAwardInfo(mapId)` 查不到 SHALL 返回全零配置（`CSUserCfgMgr.cpp:873-880` 的
  out 参数语义）。路径常量放 `CsConfigConsts`（J1）。
- **备选（否决）**：把奖励塞进 `ServerConfig.xml` 或复用 `CsCfgManager` 的既有表。
  C++ 有独立 `CS_Award.xml` 与 `m_GuideEndAward` 表，混进去破坏配置来源单一真值。

### D4 下发通道：经 `trySendMsg(GATE_SERVER, 24581)` 自行组包

- **决定**：`GuideBattleSettlementService` 用
  `centralServerConnector.getConnectionManager().trySendMsg(
  ConnectionServerType.GATE_SERVER, 24581, order)` 下发 302 / 300；
  nsid 由 `UserStatusService.resolveNsidByUserId(userId)` 取得。
  300 消息体 SHALL 照 F1 `GuideLoginService.postCurrentGuideSteps` 的语义自行组包
  （`bSkipGuide` 或 `isGuideEnd` → `allcomp=true`，否则逐项 `addTaskid`），
  SHALL NOT 改 F1 的 `postCurrentGuideSteps` 签名去适配 `gateCtx`。
- **理由**：`FinishBattleCommand` 的 ctx 是 SS 连接，拿不到 GS `gateCtx`；
  `CSToGS.OrderPostToGC` 本就是 CS→GS 方向，与 `GuideBattleCreationService` 的
  legacy 下发通道同形态（A8 线格式冻结、A5 唯一归属）。
- **备选（否决）**：给 `GuideLoginService` 加基于 connector 的重载。会改 F1 已归档代码，
  且与「本段不动既有行为」边界冲突。

### D5 逐项发放与原件跨玩家累积行为 SHALL 照抄

- **决定**：`GuideAward` 消息对象与 `bFlag` 在循环外声明、跨玩家累积
  （`CSGuideBattle.cpp:36-37`），每个玩家循环末尾按累积的 `bFlag` 给自己下发一次 302；
  `gold` / `diamond` / `exp` / `heroid` 逐项处理，`exp` 用 `User.addExp`
  （Java 侧升级逻辑未实现，留【待确认】），`heroid` 用 `UserHeroRepository.save(new UserHero(...))`
  且 `heroEndTime=PERSIST_TIME_ALWAYS`、`heroBuyTime=当前秒`。
- **理由**：A6 完整复刻；`bFlag` / `aw` 跨玩家累积虽像原件缺陷，但属可观察行为，
  SHALL 照抄并在 design / 知识库登记，SHALL NOT 静默"修正"。
- **备选（否决）**：把 `bFlag` 与 `aw` 移进循环内每玩家重置。会改变多真人场景的下发内容，
  与 C++ 不一致。

### D6 进度推进、重下发与落库

- **决定**：`taskId>0` 时先 `CheckGuideTaskId` 等价判据
  （`guideStepDao.isGuideEnd(userId)` 或 `completedTaskIds(userId).contains(taskId)`，
  不改 F1 dao）；通过则 `guideStepDao.appendTask(userId, taskId, false)`，
  `appendTask` 返回 true 才组 300 快照下发（对齐 `UpdateGuideInfo` 返回 true 时 `continue`）；
  之后 `guideStepDao.flushChanged(userId)` 与 `userStatusService.updateUserInfo(user)`，
  对齐 `DBPoster_UpdateUser(pUser)`。资源与进度写 SHALL 全在全局 actor 命令链内。
- **理由**：J7 状态写经 dao 具名入口；`.codebuddy/rules/线程归属与零额外加锁规则.md`。
- **备选（否决）**：8242 之外再造一条进度推进链路。属重复造轮子，F2 已建立具名入口。

### D7 既有零消费语义锁 SHALL 随 302 落地精确化，SHALL NOT 直接删断言

- **决定**：`GuideLoginContractTest` S12、`GuideStepCompletionContractTest` S20 与
  `GuideBattleEntryContractTest` S6 的 forbidden 列表原本含 `GuideAward`（302 留【待确认】）。F3 补齐引导战专属结算后，
  判据 SHALL 精确化为「302 仅由引导结算服务组包（恰一处）+ SS 侧零发送」，
  `NotifySSGuideBattleEnd` / `16434` 的待确认断言与协议冻结断言 SHALL 保持不动。
- **理由**：与 F2 的 D7 同款 —— 零消费项转为已实施，用更细的判据替代笼统零命中，
  而不是删除断言（不降低门禁强度）。归档 change 的文字按「只增不改」冻结不动。
- **备选（否决）**：直接删掉两处 forbidden 里的 `GuideAward`。会让 302 回归无门禁。

---

## C++ 与 Java 实证（本 design 的事实底座）

### C++（前缀 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 事实 | 位置 |
|---|---|
| `OnFinish` 回 `FinishBattleResponse` 后虚调用 `CaculateResult(pFinishMsg)`，再清用户战斗态 | `CentralServer/CSBattleMgr/CSBattle.cpp:289-316`（`:296`） |
| `CCSGuideBattle::CaculateResult` 全文：循环外 `GSToGC::GuideAward aw` 与 `bool bFlag`；逐真人取奖励、`CheckGuideTaskId` 跳过、gold/diamond/exp/heroid/runeid 逐项、taskId 推进、`DBPoster_UpdateUser`、`bFlag` 才下发 | `CentralServer/CSBattleMgr/CSGuideBattle.cpp:34-115` |
| 注释「战斗结束，给予奖励，不需要结算界面。并且直接跳转到购买英雄商城」 | `CSGuideBattle.cpp:32-33` |
| 基类 `CCSBattle::CaculateResult` 的泛型战绩 / 成就 / 首胜分发（引导战不调用） | `CentralServer/CSBattleMgr/CSBattle.cpp:318-...` |
| `LoadGuideBattleEndAward`：`CS_Award.xml` → `m_GuideEndAward[mapId]`，读 `id/cp/rmb/hero/Rune/skin/exp` | `CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:824-865` |
| `GetGuideAwardInfo(mapId, cfg)` 按 mapId 查表，未命中保持全零 | `CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:873-880`；`CSCfgMgr.h:187/262` |
| `CSGuideAward` 七字段结构 | `CommonCPlus/Include/FBAll_Const.h:3578-3590` |
| `CS_Award.xml` 原件（`info mapid=1000`：id=1001, cp=2540, rmb=0, hero=0, Rune=0, skin=0, exp=150） | `conf/CSBattleMgr/CS_Award.xml:1-12` |
| `GuideAward{msgid=302, dtype{type_gold=1,type_diamond=2,type_goodsid=3}, repeated awardtype{dt,idxn}}` | `ThirdFunc/ProtoFile/GSToGC.proto:167/273-288` |
| `GuideCSStepInfo{msgid=300, allcomp, repeated taskid}` | `ThirdFunc/ProtoFile/GSToGC.proto:165/266-271` |

### Java（路径以 `java_last-war/` 为根）

| 事实 | 位置 |
|---|---|
| 结算命令链与 `battleSettlementService.settleBattle(battle, finishBattle)` 调用 | `handler/FinishBattleCommand.java`、`battle/BattleManager.java:252-291` |
| 泛型结算主链（战绩 / 胜负 / 首胜 / 成就 / 任务） | `battle/BattleSettlementService.java:45-90`、`:231-251` |
| `Battle.getBattleType()` / `getMapId()` / `getPlayers()` | `battle/model/Battle.java:73/142/165` |
| `User.addExp` / `addGold` / `addGems`（addExp 仅累加，升级逻辑未实现） | `user/model/User.java:171-188` |
| `UserStatusService.updateUserInfo` / `resolveNsidByUserId` | `service/UserStatusService.java:820/742` |
| `UserHeroRepository` / `UserHero.PERSIST_TIME_ALWAYS` | `hero/UserHeroRepository.java`、`hero/UserHero.java` |
| legacy 按服务类型下发通道 | `service/GuideBattleCreationService.java:291-296`；`common/connection/ServerConnectionManager.java:423` |
| F1 `GuideStepDao` 具名入口、`DevUnlockCfgManager.isSkipGuide()`、300 组包语义 | `user/guide/GuideStepDao.java`、`config/cs/DevUnlockCfgManager.java`、`service/GuideLoginService.java:78-95` |
| `CfgXml` API 与 F1 配置管理器先例 | `common/config/cs/CfgXml.java:27-108`、`config/cs/DevUnlockCfgManager.java` |

---

## 新增 / 改动文件清单（每个 `.java` 恰好一个顶层类型，A10）

| 文件（目录） | 顶层类型 / 契约 | 落点理由 |
|---|---|---|
| `central-server/.../config/cs/GuideAwardCfg.java` | `GuideAwardCfg` / `ProcessPojo` | 纯数据载体，Lombok `@Getter`/`@Setter`，零手写方法（4.1.1） |
| `central-server/.../config/cs/GuideAwardCfgManager.java` | `GuideAwardCfgManager` / `ProcessDao` | 进程级配置读取，同 `CsUserCfgManager` / `DevUnlockCfgManager`；常量进 `CsConfigConsts`（J1） |
| `central-server/.../battle/GuideBattleSettlementService.java` | `GuideBattleSettlementService` / `ProcessService` | 非 tick 业务编排，照既有 `*SettlementService` 形态；只传 id 键给 dao（J7） |
| `central-server/.../config/cs/CsConfigConsts.java` | `CsConfigConsts`（追加 `GUIDE_AWARD_CFG_PATH`） | J1 常量集中 |
| `central-server/src/main/resources/CSBattleMgr/CS_Award.xml` | 资源 | 对齐 C++ `conf/CSBattleMgr/CS_Award.xml`，UTF-8 无 BOM |
| `central-server/.../battle/BattleSettlementService.java` | `BattleSettlementService` | D2 分流点；既有泛型主链不动 |
| `central-server/src/test/.../GuideBattleEntryContractTest.java`、`service/GuideLoginContractTest.java`、`service/GuideStepCompletionContractTest.java` | 三个语义锁测试类 | S6 / S12 / S20 的 302 判据精确化（D7），16434 / `NotifySSGuideBattleEnd` 待确认断言不动 |
| `central-server/.../bootstrap/CentralRuntimeBootstrap.java` | `CentralRuntimeBootstrap` | 显式 new + configure 装配（A2） |
| `central-server/src/test/.../config/cs/GuideAwardCfgManagerTest.java` | 测试 | S23 配置加载 |
| `central-server/src/test/.../battle/GuideBattleSettlementServiceTest.java` | 测试 | S21/S22/S24/S25/S26/S27 |
| `central-server/src/test/.../battle/GuideBattleAwardContractTest.java` | 语义锁 | S28 协议冻结与线程归属 |

依赖方向 SHALL 沿 service（`GuideBattleSettlementService` / `BattleSettlementService`）
→ dao（`GuideAwardCfgManager` / `GuideStepDao` / `UserHeroRepository`）→ pojo
（`GuideAwardCfg` / `GuideStepState` / `User`），单向无穿透；三套契约族互斥。

## Risks / Trade-offs

- [`bFlag` / `aw` 跨玩家累积是原件缺陷] → D5 已实证并决定照抄，SHALL NOT 静默修正；
  在测试与知识库登记该行为。
- [Java 侧 `addExp` 无升级逻辑、`SynCurGold` 等无消费点] → D1 留【待确认】，
  SHALL NOT 自造升级服务或资源同步消息。
- [F3 自行组 300 包与 F1 `GuideLoginService` 有重复逻辑] → D4 已论证下发通道不同；
  项目既有 `sendToClient` 多形态先例，SHALL NOT 为此重构 F1 已归档代码。
- [按 battleType 分流时 `battle.getBattleType()` 可能为 null] → 判据 SHALL 用
  `BattleType.Guide1 == battle.getBattleType()`（常量在左）避免 NPE，null 走泛型主链。
- [`getPlayers()` 是 `Set<Long>` 无序] → C++ `GetUserMap()` 是 `std::map` 有序；
  奖励发放顺序不影响逐玩家语义，差异登记在知识库，SHALL NOT 自造排序结构。
- [真机未验证被写成闭环] → Unity 真机全流程属评估 change 3.1，保留未勾选。

## Migration Plan

新增类与既有结算服务的分支扩展，按**停服更新**发布（A10 结构变更：新增方法 / 字段 /
`implements` 属 P1/P6，SHALL NOT 走热更 patch）。不改表结构与既有协议；
`CS_Award.xml` 用 `CfgXml.loadRoot` 在启动期读一次，缺失属启动失败（与既有配置管理器一致）。
回滚 = 回退本段本地 commit（未 push）。

## Open Questions /【待确认】

1. **【待确认】** `runeid` / `skinid` 分支与 `SynCurGold` / `SynCurDiamond` /
   `SynUserLvInfo` 资源同步下发：Java 侧无等价仓储 / 消息与消费点，C++ 配置值恒 0。
2. **【待确认】** C++ `CheckUpgrade(exp)` 的升级逻辑在 Java `User.addExp` 中未实现，
   `SynUserLvInfo` 亦无对应下发。
3. **【待确认】** Unity 客户端对 `GuideAward`(302) 的解析与「直接跳购买英雄商城」表现，
   协议契约以 `ThirdFunc/ProtoFile/GSToGC.proto` 为准。
4. **【待确认】** 真机「引导战结束 → 302 奖励 → 300 重下发 → 重登进度」全流程与运行日志实证；
   AI 无法代跑，保留未勾选。

## Architecture Principles Compliance

| # | 原则 | 本 change | 落实位置 |
|---|---|---|---|
| 1 | SRP | 触及 | 配置模型 / 配置管理 / 结算编排各司一职 |
| 2 | OCP | 触及 | 经既有结算入口按类型分流扩展，SHALL NOT 改命令通道与泛型主链 |
| 3 | LSP | 不涉及 | 不新增继承关系 |
| 4 | DIP | 触及 | 依赖经 `configure(...)` 显式注入 |
| 5 | ISP | 触及 | 沿用既有窄接口与 `CrudRepository` |
| 6 | LoD | 触及 | service 经 dao 具名入口访问状态，SHALL NOT 穿透内部 Map |
| 7 | CARP | 触及 | 组合注入而非继承复用泛型结算 |
| 8 | A1 BattleSession 边界 | 不涉及 | 不触碰 `BattleSession` |
| 9 | A2 编译期 DI / 无 Spring | 触及 | 显式 new + configure；SHALL NOT `getInstance()` / 容器反查 / Spring 注解 |
| 10 | A3 VirtualExecutors | 不涉及 | SHALL NOT 新建虚拟线程，复用既有全局 actor 命令链 |
| 11 | A4 Nacos 无兜底 | 不涉及 | 不改服务发现 |
| 12 | A5 路由唯一归属 | 触及 | 302 / 300 经既有 24581，SHALL NOT 新建认领者 |
| 13 | A6 完整复刻 / 无死代码 | 触及（重点） | D1/D5；照抄原件累积行为，SHALL NOT 自造无仓储分支 |
| 14 | A7 实体 GUID | 不涉及 | 不产生 battle 内 objguid |
| 15 | A8 线格式冻结 | 触及（重点） | 五个 `.proto` 零改动；`CSToGS.OrderPostToGC` 既有帧格式 |
| 16 | A9 外部源码只读 | 触及（重点） | C++ / Unity 仅 Read / Grep；引用绝对路径 + 实测行号 |
| 17 | A10 一文件一主体 | 触及（重点） | 3 个新 `.java` 各一个顶层类型，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / 任何 switch |
| 18 | A10 结构变更 / patch | 触及 | 新增类、改 `configure` / `implements` 属 P1/P6，停服更新发布 |
| 19 | A10 四层卫生 J1–J9 | 触及（重点） | 常量进 `CsConfigConsts`（J1）；业务后缀类恰好一个契约（J2/J3）；无 `transient`（J4）；pojo 不持上层窄接口字段（J5）；实体只存 id 键（J6）；状态写走 dao 具名入口（J7）；无业务 `*Utils`（J8）；无 `BattleSession` 字段（J9） |
| 20 | 源文件规模 | 触及 | 每类远低于 2000 / 每方法远低于 200 有效行，SHALL NOT 加进 `java_size_allowlist.txt` |

补充门禁（规则级）：`.codebuddy/rules/线程归属与零额外加锁规则.md`（`check_all.py` step 3，
SHALL NOT 扩基线）、`.codebuddy/rules/JVM热更友好编码规范.md`（step 5/6）、
`.codebuddy/rules/Java源文件规模规范.md`（step 12）、`移植文档沉淀规则.md`（归档前 doc-syncer，
token=`cs`）。

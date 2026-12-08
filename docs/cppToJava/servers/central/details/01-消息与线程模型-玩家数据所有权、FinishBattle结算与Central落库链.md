## 背景与范围

这篇文档专门回答一个非常具体的问题：**C++ `SceneServer` 里的玩家/属性相关“DB 链路”到底是不是 `SceneServer -> CentralServer -> DB/Redis`，以及主链是怎么走的。**

它重点覆盖：

- `CentralServer` 在登录阶段怎样把玩家权威数据从 Redis / MySQL 装入内存
- `CCSBattle::Start()` 怎样把玩家快照下发给 `SceneServer`
- `CSSBattleMgr / CSSBattle / CSSUser` 在 `SceneServer` 里实际持有什么运行时数据
- `CSSBattle::PostMsgToCS_BattleEnd(...)` 怎样把结果回传给 `CentralServer`
- `CentralServer` 怎样把结果合并进 `CCSUser + SUserDBData`，再写回 MySQL 与 Redis
- 哪些协议是主闭环，哪些只是零散支线或历史残留

本文不展开：

- 战斗内部的移动、伤害、技能、AOI 细节
- 登录鉴权、账号表细节、邮件/好友/商城等非 battle 主链业务
- Java 当前实现细节，只在最后给迁移提示

---

## 结论摘要

- **是的，C++ 主设计就是 `SceneServer` 不直接主持久化玩家数据，而是把战斗结果发回 `CentralServer`，再由 `CentralServer` 统一合并与落库。**
- **`SceneServer` 中的 `CSSUser` 不是权威玩家实体，更像“战斗期用户快照 / 运行时视图”。** 它只持有 `guid/netInfo/nickname/gold/diamond/vip/canUseHero/runePages/battleId` 以及战斗中累计的消耗量。
- **真正的权威玩家数据在 `CentralServer` 的 `CCSUser + SUserDBData`。** 登录时优先从 Redis `usercache:*` 载入，未命中再回源 MySQL。
- **战斗主闭环的核心协议是 `CSToSS::CreateBattle` 与 `SSToCS::FinishBattle`。** 前者是输入快照，后者是输出结果快照。
- **真正的 MySQL 落库不在 `SceneServer`。** 落库主链是 `DBPoster_UpdateUser(...) -> UpdateUserDbData(...) -> CSToDB::UpdateUser -> DBAsynUpdateUserCallback(...) -> ExecQuery(...)`。
- **Redis 也由 `CentralServer` 管。** 玩家从内存淘汰前会 `SaveToRedis()`，把英雄、符文、好友、物品、邮件和基础统计写回 `usercache:*`。
- **`AskAddGold` / `AskChangeFirstWinTime` 是存在的零散补写消息，但不是当前 battle 主链中心。** `AskUpdateData` 也有接收端，但当前源码未看到稳定发送闭环。
- **`ReportUserOffline` 与 `FinishBattleResponse` 在当前源码里更像弱依赖/历史残留。** `ReportUserOffline` 有发送定义但未见 `CS` 注册消费；`FinishBattleResponse` 由 `CS` 回发，但 `SS` 当前未见主 handler 消费。

---

## 关键类与职责

### 1. `CCSUserMgr`

- `CentralServer` 的用户权威入口。
- 负责：
  - 登录阶段按 `guid` / 用户名查内存、Redis、MySQL
  - 管理 `CCSUser` 生命周期
  - 定时/下线触发脏数据存盘
  - 把用户移出内存前写回 Redis

### 2. `CCSUser`

- `CentralServer` 中的权威玩家对象。
- 持有：
  - `SUserDBData`（基础资产、等级、统计、任务等）
  - 英雄、符文、物品、好友、邮件等长期数据
  - 在线状态、battle 归属、netInfo
- 它才是“玩家长期状态所有者”。

### 3. `SUserDBData`

- `CentralServer` 的长期 DB 数据结构。
- 通过 `ChangeUserDbData(...)` 改动字段，同时打脏标记。
- `CCSUserDbDataMgr::UpdateUserDbData(...)` 会把脏标记转成 SQL `update gameuser set ... where obj_id=...`。

### 4. `CCSBattle`

- `CentralServer` 单场战斗的编排器。
- 负责：
  - 从 `CCSUser` 读取权威数据
  - 组装 `CreateBattle` 快照发给 `SceneServer`
  - 接收 `FinishBattle` 后把结果合并回 `CCSUser`

### 5. `CSSBattleMgr`

- `SceneServer` 接收 `CS -> SS` 战斗消息的入口。
- 当前与玩家权威数据相关的主入口主要是：
  - `OnMsgFromCS_CreateBattle(...)`
  - `OnMsgFromCS_UserOnline(...)`
  - `OnMsgFromCS_UserOffline(...)`

### 6. `CSSBattle`

- `SceneServer` 单场战斗运行时。
- 负责：
  - 建立战场与 battle-user runtime
  - 在战斗结束时组装 `SSToCS::FinishBattle`

### 7. `CSSUser`

- `SceneServer` 的战斗期用户快照对象，不是权威持久化实体。
- 它当前保存的核心内容是：
  - `guid`
  - `netInfo`
  - `nickname`
  - `diamond / diamondUsed`
  - `gold / goldUsed`
  - `vipLv`
  - `canUseHeroList`
  - `runePages`
  - `battleId`
- 这些数据都服务于“本局战斗执行与结算回传”，不是主持久化模型。

---

## 核心函数与调用链

### 1. 登录载入链：权威数据先进入 `CentralServer`

`CCSUserMgr::UserAskLogin(...)`
→ 判断用户是否已在内存
→ 若不在内存，优先发 Redis `HMGET usercache:%llu ...`
→ Redis 未命中时发送 `CSToDB::QueryUserReq`
→ `DBToCS::QueryUser`
→ `CCSUserMgr::SynHandleQueryUserCallback(...)`
→ 创建/装配 `CCSUser`
→ `CCSUser::LoadDBData(...)`

这条链说明：

- **玩家长期数据的装载入口在 `CentralServer`，不是 `SceneServer`。**
- `SceneServer` 在 battle 开始前不会自己查 MySQL，也不会自己查 Redis。
- `CentralServer` 会先把玩家权威状态装入 `CCSUser` 内存对象，再决定是否建战。

### 2. 建战输入链：`CentralServer` 下发玩家快照给 `SceneServer`

`CCSBattle::Start()`
→ 组装 `CSToSS::CreateBattle`
→ 为每个用户填充 `guid/seat/grpId/nickname/diamond/gold/vipLv/usernetinfo`
→ `AddBattleHeroAndOtherList(...)` 填充 `canUseHeroList/runePages`
→ `PostMsgToSS(...)`
→ `CSSBattleMgr::OnMsgFromCS_CreateBattle(...)`
→ 创建 `CSSBattle`
→ 为每个非 AI 玩家创建/复用 `CSSUser`
→ 把 `nickname/diamond/gold/vipLv/canUseHero/runePages/battleId` 写入 `CSSUser`

这条链说明：

- `SceneServer` 获取玩家数据的方式是 **接收 `CreateBattle` 快照**。
- `SceneServer` 侧玩家对象并不是从 DB 查出来，而是从 `CentralServer` 下发内容构造出来的。
- 从设计语义看，这就是非常典型的 **“输入快照下发”**。

### 3. 战斗运行期：`SceneServer` 只累计运行时结果

`CSSBattle` / `CSSHero` / `CSSUser` 在战斗期会持续累计：

- 英雄击杀、死亡、助攻、拆塔
- 最后一击、总战力、英雄等级
- 金币/钻石消耗（`goldUsed` / `diamondUsed`）

这些结果并不会直接落库，而是暂存在 `SceneServer` runtime 中，等战斗结束一次性回传。

### 4. 结算输出链：`SceneServer` 把结果发回 `CentralServer`

`CSSBattle::PostMsgToCS_BattleEnd(...)`
→ 组装 `SSToCS::FinishBattle`
→ 写入 `battleId/winGrpId`
→ 对每个玩家写入 `BattleUserData`：
  - `guid`
  - `heroguid`
  - `timeinsecond`
  - `ifend`
  - `heroid`
  - `runepage`
  - `deadtimes`
  - `herokills`
  - `destorybuilding`
  - `diamondused`
  - `goldused`
  - `lasthitnum`
  - `asskillnum`
  - `herolv`
  - `totalcp`
→ `CSSWorkThreadMgr::PostMsgToCS(...)`

这条链说明：

- **`FinishBattle` 才是 C++ 玩家/属性相关 DB 链路的主结果出口。**
- `SceneServer` 并不把这些字段直接 update 到库，而是交给 `CentralServer` 统一消费。

### 5. 结果消费链：`CentralServer` 合并回权威玩家数据

`CCSBattleMgr::OnMsgFromSS_FinishedBattle(...)`
→ 找到 battle
→ `CCSBattle::OnFinish(pFinishMsg)`
→ `CCSBattle::CaculateResult(pFinishMsg)`

`CaculateResult(...)` 里会把 `FinishBattle` 中的结果合并进 `CCSUser`：

- 胜方：`TotalWinInns + 1`
- 所有人：`TotalGameInns + 1`
- 累加 `TotalDeadTimes / TotalHeroKills / TotalDestoryBuild / TotalAssist`
- 若有 `diamondused / goldused`，从权威资产扣减
- 触发任务事件：`TT_GameWin / TT_GamePlay / TT_KillPlayer / TT_KillBuild`
- 再按战斗时长和胜负关系计算经验、金币、首胜奖励
- 更新 `LastFirstWinTime / UserLv / UserLvExp / Gold`
- 同步当前资产给客户端

这条链说明：

- **长期玩家统计是在 `CentralServer` 合并，不是在 `SceneServer` 改。**
- 如果把 Java 的 `Player / PlayerAttribute` 链路改成“发消息给 central-server”，真正应对齐的就是这个语义：
  - `scene-server` 回传 **结果快照**
  - `central-server` 统一做 **资产扣增、经验结算、任务/活动触发、持久化**

### 6. MySQL 落库链：由 `CentralServer` 的 DB 线程执行

`CCSUser::CheckDbSaveTimer(...)`
或 `CCSUser::OnOffline()`
→ `CCSUserMgr::DBPoster_UpdateUser(this)`
→ `CCSUserDbDataMgr::UpdateUserDbData(psUserDBData, stream)`
→ 生成 `update gameuser set ... where obj_id=...;`
→ 组装 `CSToDB::UpdateUser`
→ `m_UserCacheDBActiveWrapper->EncodeAndSendToDBThread(...)`
→ `CCSUserMgr::UserCacheDBAsynHandler(...)`
→ `DBAsynUpdateUserCallback(...)`
→ `ExecQuery("begin;set autocommit=0;")`
→ `ExecQuery(sqlstr)`
→ `ExecQuery("commit;")`

这条链说明：

- **真正的 DB SQL 执行线程在 `CentralServer`。**
- `SceneServer` 根本不在这条落库链上。
- 所以从架构所有权看，`Player / PlayerAttribute` 在 Java 里继续留在 `scene-server` 直接 JPA 落库，其实和 C++ 主设计是不一致的。

### 7. Redis 回写链：玩家从内存移除前由 `CentralServer` 写回缓存

`CCSUser::OnOffline()`
→ 设置 `offlineTime`
→ `CCSUserMgr::OnUserOffline(...)` 清理在线映射
→ battle 结束且已 free 后 `CheckIfCanRemoveUser(...)`
→ `RemoveUser(...)`
→ `DBPoster_UpdateUser(...)`
→ `SaveToRedis()`
→ `HMSET usercache:%llu ...`
→ 删除内存中的 `CCSUser`

这条链说明：

- `CentralServer` 不只是 MySQL 所有者，也是 Redis 缓存所有者。
- Redis 中保存了英雄、符文、好友、黑名单、物品、邮件和基础统计等用户长数据。
- `SceneServer` 仍然不直接碰这条缓存链。

---

## 协议与字段语义

### 1. `CSToSS::CreateBattle`

关键字段：

- `battleid`
- `mapid`
- `battletype`
- `userinfo[]`

`userinfo[]` 里的玩家核心字段：

- `usernetinfo`
- `guid`
- `seat`
- `grpID`
- `nickName`
- `diamond`
- `gold`
- `vipLv`
- `canUseHeroList[]`
- `runePages[]`

语义：

- **把单场 battle 所需的玩家输入快照一次性下发给 `SceneServer`。**

### 2. `SSToCS::FinishBattle`

关键字段：

- `battleid`
- `winGrpID`
- `battelUserDataList[]`

`BattleUserData` 核心字段：

- `guid`
- `heroguid`
- `timeinsecond`
- `ifEnd`
- `heroid`
- `runepage`
- `deadtimes`
- `herokills`
- `destorybuilding`
- `diamondused`
- `goldused`
- `lasthitnum`
- `asskillnum`
- `herolv`
- `totalcp`

语义：

- **把 battle 的逐玩家结果快照回传给 `CentralServer`。**

### 3. `CSToDB::UpdateUser`

关键字段：

- `guid`
- `sqlstr`

语义：

- `CentralServer` 已经把玩家脏字段整理成 SQL，交给 DB 线程执行。

---

## 主链 vs 支线 / 残留消息

### 1. 当前确认的主链

真正稳定闭环的是：

- `QueryUserReq / Redis HMGET`（登录装载）
- `CreateBattle`（输入快照）
- `FinishBattle`（结果快照）
- `UpdateUser`（`CS -> DB` 落库）
- `SaveToRedis`（`CS -> Redis` 缓存回写）

### 2. 零散支线

`SSUser_MsgPoster.cpp` 里定义了：

- `PostMsgToCS_AskAddGold(...)`
- `PostMsgToCS_AskChangeFirstWinTime(...)`
- `PostMsgToCS_UserOffline()`

但当前源码检索结论是：

- `AskAddGold`、`AskChangeFirstWinTime` 在 `CentralServer` 有 handler，属于 **账户侧零散补写接口**。
- 当前 `SceneServer` 代码里没有看到它们的稳定调用点，所以 **不是 battle 主链中心**。
- `ReportUserOffline` 有发送定义，但当前 `CCSUserMgr::RegisterMsgHandle(...)` 未注册对应消费，说明它不是当前稳定闭环的一部分。
- `AskUpdateData` 在 `CentralServer` 也有接收端 `UpdateUserInfo(...)`，但当前 `SceneServer` 主链未检索到发送端，说明它更像旧方案/旁路接口。

### 3. 弱依赖确认包

- `CCSBattle::OnFinish(...)` 会给 `SceneServer` 回 `CSToSS::FinishBattleResponse`。
- 但当前 `SceneServer` 检索未见 `FinishBattleResponse` 的主 handler 消费。
- 所以它更像轻量 ACK，而不是 battle 结果主链核心节点。

---

## 为什么这样设计

### 1. 把长期状态所有权集中在 `CentralServer`

- 用户资产、经验、等级、任务、活动、Redis、MySQL 都集中在 `CentralServer`。
- 这样 `SceneServer` 可以专注战斗运行，不必承担账户一致性与持久化复杂度。

### 2. 把 `SceneServer` 做成高性能运行域

- 战斗前一次性喂足 `CreateBattle` 输入。
- 战斗后一次性吐回 `FinishBattle` 输出。
- 中间尽量不跨服查长期数据、不直接写库。

### 3. 便于扩缩容与故障恢复

- `SceneServer` 可以更轻地扩缩容。
- `CentralServer` 负责缓存与 DB 一致性，对账、重试、脏标记都更容易集中处理。

---

## 优点 / 局限 / 坑点

### 优点

- **边界清楚**：`SS` 负责战斗 runtime，`CS` 负责权威用户状态。
- **性能友好**：战斗中尽量少做跨服务强依赖。
- **易于迁移成事件式结算**：`FinishBattle` 天然就是结算事件载荷。

### 局限

- `AskAddGold` / `AskChangeFirstWinTime` / `AskUpdateData` 这类支线让协议面显得有些散。
- `FinishBattleResponse` / `ReportUserOffline` 这类弱依赖消息容易让人误判主链。

### 最容易误判的点

- **误把 `CSSUser` 当成持久化玩家实体。** 实际它只是 battle runtime 快照。
- **误以为 `SceneServer` 会直接 update 玩家表。** 当前源码主链并不是这样。
- **误把 `AskAddGold` 之类零散消息当成主结算链。** 真正主链是 `FinishBattle -> CaculateResult -> DBPoster_UpdateUser`。
- **把 Java `Player / PlayerAttribute` 命名直接映射到 C++。** C++ 更接近的是：
  - `SceneServer`：`CSSUser`（战斗期快照）
  - `CentralServer`：`CCSUser + SUserDBData`（长期权威数据）

---

## Java 迁移提示

### 1. `scene-server` 里应该保留什么语义

如果把 Java 当前 `Player / PlayerAttribute` 剩余 DB 链路改成“发消息给 `central-server`”，建议保留以下 C++ 语义：

- `scene-server` 只保留 battle 运行所需快照
- 不再把长期玩家资产当作 `scene-server` 权威数据
- 战斗结束时发一条 **逐玩家结果快照** 给 `central-server`

### 2. `central-server` 应承担什么职责

建议由 `central-server` 统一负责：

- 资产扣减/奖励发放
- 总局数、胜场、击杀、死亡、拆塔、助攻等长期统计
- 经验、等级、首胜时间等成长数据
- 任务、活动、成就等下游触发
- MySQL 持久化与 Redis 缓存回写

### 3. Java 不要机械照抄的点

可以直接收敛掉：

- `AskAddGold`
- `AskChangeFirstWinTime`
- `AskUpdateData`
- `ReportUserOffline`

更好的方式是：

- 让 `FinishBattle` 结果载荷更完整
- 由 `central-server` 的结算应用服务统一消费并下发内部领域事件

### 4. 命名上的建议

如果后续要彻底对齐 C++ 语义，Java 里最好把概念分清：

- `scene-server`：`BattlePlayerSnapshot / RuntimePlayerContext`
- `central-server`：`User / UserProfile / UserEconomy / UserStats`

这样比继续在 `scene-server` 使用带 DB 含义的 `Player / PlayerAttribute` 更不容易误导。

### 5. 2026-04-09 基线收口补记

为避免 Java 现状偏离 C++ 的“`SceneServer` 不主持久化、`CentralServer` 统一落账”主设计，这一轮把最容易反复漂移的两条工程基线都继续收到了更明确的终态：

- **`scene-server` 本地玩家 JPA 遗留层已正式退出**：在 `BattleService.finishBattle(...) -> SSToCS.FinishBattle -> FinishBattleHandler -> BattleManager.completeBattleFromSceneResult(...) -> BattleSettlementService -> UserStatusService` 主链已经稳定承接 battle 结果后，`scene-server` 侧的 `Player / PlayerAttribute`、`PlayerService / PlayerAttributeService`、`PlayerRepository / PlayerAttributeRepository` 已全部删除；`SceneServerApplication` 不再保留 `@EntityScan`，`PerformanceConfig` 也去掉了 `@EnableJpaRepositories / @EnableJpaAuditing`，`DatabaseConfig` 不再创建本地 JPA `EntityManager`，`SQLiteDataSourceConfig` 也移除了对 `sceneserver.entity` 的扫描。这个状态比“只把扫描范围收紧到白名单”更接近 C++ 的真实设计：场景服彻底不再把玩家长期数据视作本地托管实体。
- **`scene-server` 的本地玩家缓存残留也一并退出**：`RedisConfig` 已移除 `players / player-attributes` 两个缓存名，旧 `CacheService` 中 `lastwar:player:* / lastwar:player_attr:*` 这组键前缀也已随文件删除一起下线，避免运行时继续给人一种“scene 仍持有本地玩家缓存”的错误信号。
- **`scene-server` 的本地 DB/缓存装配壳层也继续退出**：本轮又进一步删除了 `scene-server/pom.xml` 中面向 `MySQL / JPA / Redis / Hikari / H2 / commons-pool2 / Jedis` 的显式依赖，并在 `common` 依赖上补了 `spring-boot-starter-data-jpa / jakarta.persistence-api / spring-boot-starter-data-redis / sqlite-jdbc / hibernate-community-dialects / caffeine` 的排除，避免这些能力再通过传递依赖回流进场景服；`application.yml` 与 `application-dev-all-in-one.yml` 中也已不再保留任何本地 `datasource/jpa/redis/cache` 段，`DatabaseConfig / DatabasePoolConfig / RedisConfig / BaseRepository / BattleRepository` 五个壳文件同步删除，`SceneServerApplication` 还额外排除了 `RedisGateTokenService` 的扫描入口。这样 scene 进程在工程上也更贴近 C++ 语义：只承载 battle runtime 与 `Scene <-> Central` 协议，不再自带本地 DB/缓存装配。
- **`central-server` all-in-one/dev 的 battle 统计 SQLite 落盘基线继续保留**：`JdbcStatusRepository` 仍负责 `total_battle_count / total_kills / total_deaths / total_assists / total_destroy_buildings / total_last_hits / total_diamond_used / total_gold_used` 的自动补列、`insert/update` SQL 写入与 legacy `players` 表重建保值，确保 `FinishBattle -> BattleSettlementService -> UserStatusService` 的结算结果不会只停留在内存。
- **回归锚点也同步更新**：本轮除了保留 `JdbcStatusRepositoryTest` 这条 central 落盘基线，还新增确认了 `BattleServiceFinishBattleReportTest`、`BattleUnitEventBridgeServiceTest`、`BattlePlayerMembershipServiceTest`、`BattlePlayerRuntimeServiceTest`、`BattleSessionRuntimeFactoryTest` 五条 scene battle 定向回归全部通过；同时仅覆盖旧本地玩家模型的 `PlayerServiceIntegrationTest / PlayerRepositoryIntegrationTest` 已删除，不再把已废弃的 scene 本地玩家 JPA 层当作有效基线。

这条补记的含义是：`FinishBattle -> CentralServer` 的主设计现在不再只是“battle 结果已经能统一结算”，而是进一步落实成“scene-server 侧已经不再保留本地 Player / PlayerAttribute 持久化入口”。这比此前的“JPA 白名单收紧”更接近最终态，也让后续关于玩家长期数据的讨论可以彻底围绕 `CentralServer User/StatusRepository` 展开。

---

## 源码定位

### `SceneServer`

- `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp`
  - `CSSBattleMgr::OnMsgFromCS_CreateBattle(...)`
- `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp`
  - `CSSBattle::PostMsgToCS_BattleEnd(...)`
- `SceneServer/SSBattleMgr/SSUser.h`
  - `CSSUser` 运行时字段
- `SceneServer/SSBattleMgr/SSUser_MsgPoster.cpp`
  - `AskAddGold / AskChangeFirstWinTime / ReportUserOffline` 定义

### `CentralServer`

- `CentralServer/CSBattleMgr/CSUserMgr_AskHandler.cpp`
  - `UserAskLogin(...)`
  - `UpdateUserInfo(...)`
- `CentralServer/CSBattleMgr/CSBattle.cpp`
  - `Start()`
  - `OnFinish(...)`
  - `CaculateResult(...)`
- `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp`
  - `OnMsgFromSS_FinishedBattle(...)`
- `CentralServer/CSBattleMgr/CSUserMgr_SynUserAskDBCallBack.cpp`
  - `DBPoster_UpdateUser(...)`
- `CentralServer/CSBattleMgr/CSUserDbDataMgr.cpp`
  - `UpdateUserDbData(...)`
- `CentralServer/CSBattleMgr/CSUserMgr_UserCacheDBAsynHandler.cpp`
  - `DBAsynUpdateUserCallback(...)`
- `CentralServer/CSBattleMgr/CSUser.cpp`
  - `CheckDbSaveTimer(...)`
  - `OnOffline()`
  - `SaveToRedis()`
- `CentralServer/CSBattleMgr/CSUserMgr.cpp`
  - `RemoveUser(...)`
  - `CheckIfCanRemoveUser(...)`

### 协议

- `ThirdFunc/ProtoFile/CSToSS.proto`
- `ThirdFunc/ProtoFile/SSToCS.proto`
- `ThirdFunc/ProtoFile/CSToDB.proto`

---

## 一句话记忆法

> **C++ 的玩家长期数据归 `CentralServer`，`SceneServer` 只拿建战快照、跑战斗、回传结果；真正的 DB/Redis 写回都发生在 `CentralServer`。**

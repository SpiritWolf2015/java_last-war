## Context

C++ 链路（三处原件）：

- CSSGameUnit::OnGameUnitHeartBeat（SSGameUnit.cpp:83-89）：死亡单位进入心跳后先 CheckDeadState()，再继续状态检查、CheckRecover、AI 心跳。也就是说死亡态不是「心跳短路」，而是走一条专门的死亡分支。
- CSSHero::CheckDeadState（SSHero.cpp:1846-1850）：用当前心跳 UTC 毫秒减去进入死亡动作状态的时刻（tASUTCMilsec），跨度大于等于 GetFPData(eEffectCate_ReliveTime) 时调用 GetCurBattle()->AskRebornHero(this)。
- CSSBattle::AskRebornHero（SSBattle_AskHandler.cpp:131-150）：PostMsgToGC_NotifyHeroReborn；阵营 ID 为奇数时把朝向设为 (1,0,-1)；BeginAction_Free(false)；ResetPos 到英雄出生点；FullHP；FullMP；SyncState。

复活时间的数据源：SSGUParameterMgr.cpp:55 把配置字段 n32BaseReliveTime（SFightProperty.n32ReliveSecond）写进 eEffectCate_ReliveTime。Java 侧 central 已解析（CsCfgManager 读 n32BaseReliveTime / n32ReliveGrowth），scene 侧 UnitConfigManager 把它放进 baseFp 下标 11，但目前没有任何读取方。

Java 现状的断点：
- GameUnit.onHeartBeat（917-920 行）isAlive 或 alive 为假时直接 return，死亡单位不进 checkDeadState
- Hero.checkDeadState（244-248 行）只有死亡触发，没有复活触发
- beginReliving / endReliving / reliveEndTimeMillis 三件套已存在，但只有被动技能 PassiveEffectRelive 调用 beginReliving，且没有到期消费点
- BattleRecoveryAppService.buyRebornHero 已有一套完整复活动作（复位到 HeroRuntime 出生点与朝向、notifyHeroReborn、revive(100)、updateHeroPos、notifyHeroInfoChanged），可直接对齐 AskRebornHero 复用

## Goals / Non-Goals

**Goals:**
- 死亡单位的心跳 SHALL 走 C++ 的死亡分支（先 CheckDeadState 再返回）
- 英雄死亡后 SHALL 按 baseFp 下标 11 的复活时长自动复活
- 复活动作 SHALL 对齐 AskRebornHero 的全部步骤

**Non-Goals:**
- 不做买活（AskBuyRebornHero 的金币与次数逻辑），既有 buyRebornHero 保持不变
- 不实现 C++ 被动技能复活之外的其它复活来源
- 不改 NPC 的死亡与刷新逻辑
- 不改复活时间的配置解析（已存在），只补读取方

## Decisions

### 决策 1：死亡心跳先走 checkDeadState

GameUnit.onHeartBeat 改为：死亡时先调用 checkDeadState() 再 return，与 C++ 顺序一致。
恢复与移动逻辑仍然只对存活单位执行（C++ 的 CheckRecover 内部也有 IsDead 短路，行为等价）。

### 决策 2：复活时长从单位配置取，落在 Hero 字段

UnitConfig.UnitConfig 增加 getBaseReliveSecond()（baseFp 下标 11，与既有 getBaseMaxHp 同模式）。
BattleService 创建 Hero 时（第 1004 行附近）用 getHeroConfigByTypeId(heroTypeId) 取该值并写入 Hero 的新字段 reliveTimeMillis。

### 决策 3：到期判定放在 Hero.checkDeadState，复活动作委托给 battle 层

Hero.checkDeadState：
1. 未死且血量小于等于 0 则 die()（既有）
2. 已死且尚未进入回生计时则 beginReliving(deathTime 加 reliveTimeMillis)
3. 已死且已到期则调用 session.rebornHero(objGuid)

BattleSession 只做单行委托（rebornHero 转调 BattleRecoveryAppService），
复活的编排细节留在 BattleRecoveryAppService 新增的 autoRebornHero，复用 buyRebornHero 的复位与通知步骤，
不扣金币、不改可购买次数、不发 BuyRebornSuccess。

## Risks / Trade-offs

- 死亡单位开始走心跳会增加极少量开销（每 tick 一次死亡状态检查），与 C++ 一致，可忽略
- 若配置里 n32BaseReliveTime 为 0，英雄会立即复活：这是 C++ 配置语义（跨度大于等于 0 恒成立），
  实现 SHALL NOT 自行加默认兜底值（禁止为对齐而造常量），配置缺失应作为配置问题单独处理
- 心跳由 battle 线程驱动，复活在同一线程内执行，不存在并发问题

## Architecture Principles Compliance

1. SRP：死亡判定在 GameUnit/Hero，复活编排在 BattleRecoveryAppService，通知在既有 NotifyService
2. OCP：复用既有 beginReliving 与 buyRebornHero 的编排，不新增平行实现
3. LSP：Hero 覆写 checkDeadState 属既有扩展点
4. DIP：Hero 通过 session 委托，不直接依赖通知与广播实现
5. ISP：新增 getter/setter 语义单一
6. LoD：Hero 只与 session 交互，不跨层访问配置与广播
7. CARP：不涉及继承复用
8. A1（BattleSession 边界）：BattleSession 只加一行委托，编排细节在 app service
9. A2（Spring 单例）：需要注入时用 @Autowired(required = false)，不引入 getInstance()
10. A3（VirtualExecutors）：不涉及，无新增异步
11. A4（Nacos）：不涉及
12. A5（路由唯一归属）：不涉及消息路由
13. A6（完整复刻 C++、不抄死代码）：核心依据 SSGameUnit.cpp:83-89、SSHero.cpp:1846-1850、SSBattle_AskHandler.cpp:131-150、SSGUParameterMgr.cpp:55；新增字段必须有消费点
14. A7（ID 对齐 C++）：不涉及
15. A8（线格式）：不涉及
16. A9（外部源码只读）：仅读取 cpp_lastwar

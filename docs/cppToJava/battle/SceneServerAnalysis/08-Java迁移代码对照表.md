## 1. 这份对照表的使用方式

你在 review Java 迁移代码时，通常会遇到两类疑问：

- **“这段 Java 逻辑是从 C++ 哪个文件/类/函数来的？”**
- **“Java 目前实现到什么程度？和 C++ 差了哪些关键语义/算法？”**

本表按模块给出：

- **C++ 来源定位**：尽量具体到类/核心函数
- **Java 迁移承载点**：类与方法
- **对齐程度**：
  - **已对齐**：语义/状态/算法基本一致
  - **部分对齐**：迁移了流程骨架或局部算法
  - **未覆盖**：C++ 有但 Java 侧尚无对应

---

## 2. 战斗容器与线程/消息模型

### 2.1 战斗生命周期（高层）

- **C++**：`CSSBattleMgr`（战场管理） + `CSSBattle`（单场战斗）
  - 入口：`SSBattleMgr_GCMsg.cpp` 的 `OnMsgFromGC_*` → `CSSBattle::Ask*`
  - 运行：`SSWorkThreadMgr` / `BattleLogicThreadActor` 驱动 `Battle.HeartBeat`（见 `01/02` 文档）

- **Java**：`battle/SceneBattleManager` + `battle/manager/BattleSession` + `battle/manager/EnhancedBattleSessionManager`
  - 运行：每 battle 一个虚拟线程定时心跳（`BattleSession`、`BattleHeartbeatManager`）；并且虚拟线程在 `BattleSession.start()` 中启动（构造期不启动），避免启动竞态。


- **对齐程度**：部分对齐（线程模型与消息模型粒度不同，但“每战斗独立驱动”一致）

### 2.2 消息路由

- **C++**：`CSSBattleMgr` 的 handler 表（`m_asGCMsgHandler[...] = &CSSBattleMgr::OnMsgFromGC_...`）
  - 典型：`OnMsgFromGC_AskUseSkill` → `battle->AskUseSkill(user, skillId)`

- **Java**：
  - `battle/handler/VirtualThreadBattleMessageHandler`（接收/分发）
  - `battle/processor/VirtualThreadBattleMessageProcessor`（处理链）

- **对齐程度**：部分对齐（Java 还未做到 C++ 那种“细粒度 handler + battle 内 Ask API 全覆盖”）

---

## 3. 单位（对象）模型

### 3.1 游戏对象与单位

- **C++**：
  - `CSSGameObject`（基础对象，GUID/阵营/位置）
  - `CSSGameUnit`（单位：FP、HP/MP、buf、被动、移动/视野接口）

- **Java**：
  - `gameobject/base/GameObject`
  - `gameobject/unit/GameUnit`

- **对齐程度**：部分对齐
  - Java 拥有“对象 + 单位”的分层，但 FP/EffectCate 的枚举维度与算法体系明显更简化。

---

## 4. 移动与寻路

### 4.1 移动系统入口

- **C++**：`CSSMoveMgr`
  - `AskStartMoveDir`
  - `AskStartMoveToTar`（A\*）
  - `AskStartMoveForced`
  - `OnHeartBeat` 驱动（100ms 预测步进 + 碰撞/转向/重寻路）

- **Java（当前实现落点）**：
  - 运动学更新：`move/MoveManager`（`moveInDirection/moveToPosition/updateMovement`）
  - 寻路基础设施：`move/astar/*`（`AStarPathFinder`、`GridNavMap`、动态阻挡 provider 等）
  - 入口接入：`battle/handler/VirtualThreadBattleMessageHandler`（MoveTar 先寻路，失败回退直线）
  - 路径执行：`gameobject/unit/GameUnit`（`moveToPositionWithPath` + waypoint 推进）

- **对齐程度**：部分对齐
  - 已实现对齐 `SSAStar` 的核心语义：8 邻接代价、对角启发式、`ifToTarget`、二叉堆 open 表、路径压缩、以及“站立单位作为动态阻挡”的圆形离散判定。
  - **已补齐**：静态格子阻挡 + TriBlock（以格子中心点近似）注入、MoveTar 150ms 失败节流、以及“无动态阻挡时”的路径 LRU 缓存。
  - 仍缺：C++ `SSMoveMgr` 的连续空间碰撞/转向/防穿模/重寻路等稳定性策略（例如 100ms 预测步进、`TryTurnDir`、`ResetPos/GetLastFreePosByPath` 等）。


### 4.2 强制位移（技能效果）

- **C++**：`CSSSkillEffect_Move`
  - `Begin`（选择位移目标/方向/类型）
  - `StartMove`（进入 Controlled + 调 MoveMgr 强制位移 + 发送消息）
  - `ResetPos`（防穿模修正）

- **Java（当前实现落点）**：
  - `skill/SkillEffectFactory` 的 `TELEPORT` 已实现“瞬移/强制位移”的最小闭环（`duration>0` 走 `startForceMove`，否则 `teleportTo` 并做静态阻挡附近落点修正）。

- **对齐程度**：部分对齐（有最小闭环，但缺少完整的 MoveMgr 统一驱动与碰撞修正语义）


---

## 5. 技能状态机

### 5.1 状态枚举与主循环

- **C++**：`CSSSkill`
  - `Start()` / `HeartBeat()` / `End()`
  - 关键校验：`CheckStatus/Consume/Target/CampType/Distance`
  - `DoCoolDown`：普攻特殊 CD + 技能 CD 冷却缩减

- **Java**：`skill/Skill`
  - `startCast`（设置目标、进入状态）
  - `heartBeat`（按状态转移并更新活跃效果）
  - `forceEnd`（结束）

- **对齐程度**：部分对齐
  - Java 迁移了“状态机骨架”，并已补齐部分 `CheckStatus/Target/CampType/Distance`：眩晕/被控禁用、沉默禁用非普攻、目标阵营过滤、施法距离硬限制。
  - 仍缺：缴械/致盲等更细粒度校验、普攻 CD 特殊算法、以及更严格的目标类型过滤/特殊技能校验。

### 5.2 技能管理器

- **C++**：技能容器通常在 `CSSHero` 内维护（`GetSkillArr()` 等），并在 AI/协议层触发释放
- **Java**：`skill/SkillManager`
  - `learnSkill/forgetSkill/upgradeSkill`
  - `canCastSkill/castSkill`

- **对齐程度**：部分对齐（Java 把容器抽了出来）

---

## 6. 效果系统（EffectMgr + SkillEffect）

### 6.1 效果调度与工厂

- **C++**：`CSSEffectMgr`
  - `AddEffect`：支持 DelayBegin、Begin 失败处理、Update 生命周期
  - `CreateSkillEffect`：按 `ESkillEffectType` + cfg 构造效果实例，支持触发概率
  - `AddEffectsFromCfg`：支持“模块链”与依赖效果

- **Java**：
  - `skill/SkillEffect`（基类：`begin/update/end`）
  - `skill/SkillEffectFactory`（工厂：按 `EffectType` 创建）

- **对齐程度**：部分对齐
  - Java 有 begin/update/end 与工厂框架，但缺少：Delay、依赖效果、cfg 链式展开。

### 6.2 伤害效果

- **C++**：
  - `CSSSkillEffect_Caculate`（公式系统）→ 最终落到 `CSSGameUnit::ApplyHurt`（护甲/穿透/减伤）

- **Java**：
  - `effect/DamageEffect` + `damage/DamageCalculator`

- **对齐程度**：未对齐
  - Java 的伤害模型是简化版（线性防御抵消、简单暴击、简单躲避），与 C++ 的非线性护甲、穿透、减伤、被动触发链差距很大。

### 6.3 Buff/Debuff

- **C++**：`CSSSkillEffect_Buf`
  - 互斥 `RejectId` / 覆盖 `ReplaceId` / 堆叠 `ReplaceType`（Forbit/Reset/SingleCaculate）
  - 周期触发（IntervalModelList）
  - 作为 ChildSightObject 同步给 watcher

- **Java**：
  - `buff/BuffManager` + `buff/BuffInstance`
  - `effect/BuffEffect`/`DebuffEffect`

- **对齐程度**：部分对齐
  - Java 有“独占/叠层/间隔触发”的框架，但没有完全对齐 C++ 的互斥/覆盖/重置时间语义，也缺少视野增量同步。

### 6.4 C++ 里 Java 尚未覆盖的效果类型清单

- **未覆盖**：
  - `CSSSkillEffect_Fly`（投射物/跟踪/穿透/回旋/弹跳）
  - `CSSSkillEffect_Range`（圆/矩形/扇形 AOE + 次数/间隔）
  - `CSSSkillEffect_Leading`（引导/中断/成功触发链）
  - `CSSSkillEffect_Move`（强制位移/回城/落点修正）
  - `CSSSkillEffect_Purification`（净化）
  - `CSSSkillEffect_Link`/`Switch`（组合逻辑）

---

## 7. 被动技能与触发链

- **C++**：`SSPassiveSkillMgr` + `CSSPassiveSkill`
  - Buff 能挂被动，被动也能在 `OnSkillHitTarget/ApplyHurt` 等链路触发
  - 还包含一套独立的被动效果对象：`SSPassitiveEffect_*`
    - `BloodSeek`：按伤害/血量比例给自己回血
    - `Rebound`：按伤害/血量比例对目标反弹扣血
    - `Relive`：延迟一段时间后回补 HP/MP，并结束“回生动作”

- **Java**：
  - `effect/StatusEffectManager`（名字像被动/状态，但语义并不等价 C++ 被动技能）

- **对齐程度**：未对齐

---

## 8. AI

### 8.1 C++ 机器人 AI：配置驱动行为树

- **C++**：`CSSAI_HeroRobot` + `SSBTree*`
  - `PrepareSkill` 会动态构造候选技能表
  - `SkillInDist` 过滤技能距离
  - `UseSkill` 统一落到 `AskUseSkill/AskUseGoods`

- **Java（当前实现落点）**：
  - `battle/system/RobotAiSystem`：在 battle tick 中驱动机器人（闭环已打通）。
  - `ai/BehaviorTree` + `ai/robot/RobotHeroBehaviorTreeFactory`：行为树框架 + 机器人节点装配（目前主要是代码装配，不是配置驱动）。
  - `ai/AIController`：通用 NPC AI 原型（仍存在 TODO，且尚未明确收口到 battle 的 command/消息入口）。

- **对齐程度**：部分对齐
  - Java 已能验证“选目标→追击→普攻/放技能”的最小闭环，但与 C++ 的“配置驱动节点模型 + 复用 Hero AI 执行层”的完整语义仍有差距。


---

## 9. 视野（Sight/AOI）

- **C++**：`CSSightMgr` + `CSSight` + `ISSightObject/ISSightLight`
  - 增量同步（Appear/Disappear）
  - ChildSightObject（buff/挂件跟随）
  - 500ms 全量 + Sensitive 高频优化

- **Java（当前实现落点）**：`battle/system/SightSystem` + `sight/cssight/CssSightMgr`
  - 可见集合增量 diff（Appear/Disappear）
  - ChildSightObject（bind/unbind + 立即补发）
  - 500ms 全量 + 非全量仅敏感对象
  - AOI 定向发送：`aoiSendToVisibleWatchers`

- **对齐程度**：部分对齐（仍缺 OB、隐身规则、多 Sight 容器等完整模型）


---

## 10. 我建议你 review 时的“定位套路”

当你看到某段 Java 逻辑时，可以用下面的关键词反查 C++ 源码：

- **技能状态机**：`SkillState` / `PREPARING/RELEASING` → C++ `CSSSkill::HeartBeat`
- **效果工厂**：`SkillEffectFactory` / `EffectType` → C++ `CSSEffectMgr::CreateSkillEffect`
- **buff 叠层/驱散**：`BuffManager` / `dispel` → C++ `CSSSkillEffect_Buf` / `CSSSkillEffect_Purification`
- **位移/回城/传送**：`Move` / `teleport` → C++ `CSSSkillEffect_Move` + `CSSMoveMgr`
- **AOE/投射物**：`range/projectile` → C++ `CSSSkillEffect_Range/Fly`

如果你愿意，我也可以在你指定的某个 Java 文件上做“逐方法”对照（每个方法标注对应 C++ 函数和调用链）。

### 目标
把 C++ 场景服的“选英雄 → 加载 → 真正开打（生成与入场 + Playing tick）→ 结算”逻辑，按阶段 ABCD 渐进式移植到 Java `scene-server`（all-in-one 可跑，robot-client 可验证）。

---

### C++ 场景服真实实现：关键类 / 状态 / 函数（精确到源码文件）

#### 核心战斗对象：`CSSBattle`
- **头文件**：`SceneServer/SSBattleMgr/SSBattle.h`
  - **状态枚举**：`enum ESSBattleState { eSSBS_SelectHero, eSSBS_SelectRune, eSSBS_Loading, eSSBS_Playing, eSSBS_Finished }`
  - **心跳与状态推进**：
    - `INT32 CSSBattle::OnHeartBeat(TIME_MILSEC tUTCMilsec, TIME_TICK tTickSpan)`
    - `void  CSSBattle::CheckSelectHeroTimeout(TIME_MILSEC tCurUTCMilsec)`
    - `void  CSSBattle::CheckLoadingTimeOut(TIME_MILSEC tUTCMilsec)`
    - `void  CSSBattle::SetBattleState(ESSBattleState state, BOOLEAN ifSendToClient = TRUE)`
  - **选英雄入口（只记录与广播，不直接开打）**：
    - `INT32 CSSBattle::AskSelectHero(CSSUser *piUser, INT32 heroType)`

- **实现文件**：`SceneServer/SSBattleMgr/SSBattle.cpp`
  - `OnHeartBeat(...)` 内部会依次驱动：
    - `CheckSelectHeroTimeout(...)`（到点或全选完 → 进入下一阶段）
    - `CheckSelectRuneTimeout(...)`（到点 → 进入 Loading）
    - `CheckLoadingTimeOut(...)`（到点或全加载完 → **执行生成与入场** → `SetBattleState(eSSBS_Playing)`）
    - `DoPlayHeartBeat(...)`（Playing 中持续 tick）

- **选英雄处理实现**：`SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp`
  - `INT32 CSSBattle::AskSelectHero(CSSUser *piUser, INT32 heroType)`
  - 语义：记录玩家选择（`bIfHeroChoosed` 等），并广播给其他玩家；**并不直接切到 Playing**。

#### 关键 GC 消息入口（16386 / 16506）
- **协议定义**：
  - `ThirdFunc/ProtoFile/GCToSS.proto`
    - `eMsgToGSToSSFromGC_AskEnterBattle = 16386`
    - `eMsgToGSToSSFromGC_AskSelectHero  = 16506`

- **注册映射（GC msg id → handler）**：`SceneServer/SSBattleMgr/SSBattleMgr.cpp`
  - `m_asGCMsgHandler[GCToSS::eMsgToGSToSSFromGC_AskEnterBattle] = &CSSBattleMgr::OnMsgFromGC_AskEnterBattle;`
  - `m_asGCMsgHandler[GCToSS::eMsgToGSToSSFromGC_AskSelectHero]  = &CSSBattleMgr::OnMsgFromGC_AskSeleteHero;`

- **16386 实现（EnterBattle）**：`SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp`
  - `INT32 CSSBattleMgr::OnMsgFromGC_AskEnterBattle(ISSGSInfo *piGSInfo, INT32 n32GCNSID, const char* pData, int n32DataLength)`
  - 内部会调用：`CSSBattle::PostMsgToGC_EnterBattleState(...)`

- **EnterBattle 回包**：`SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp`
  - `INT32 CSSBattle::PostMsgToGC_EnterBattleState(CSSUser* pcUser, int64_t clientTime)`

- **16506 实现（SelectHero）**：`SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp`
  - `INT32 CSSBattleMgr::OnMsgFromGC_AskSeleteHero(ISSGSInfo *piGSInfo, INT32 n32GCNSID, const char* pData, int n32DataLength)`
  - 内部会转调：`CSSBattle::AskSelectHero(...)`

#### CreateBattle（16500）说明：它是 CS→SS，不是 GC→SS
- **协议定义**：`ThirdFunc/ProtoFile/CSToSS.proto`
  - `eMsgToSSFromCS_CreateBattle = 16500`
- **SceneServer 处理**：
  - `SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp`（逻辑线程分发 `case CSToSS::eMsgToSSFromCS_CreateBattle`）
  - `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp`
    - `INT32 CSSBattleMgr::OnMsgFromCS_CreateBattle(const char* pData, int n32DataLength)`

---

### Java 移植现状（对照 C++ 的“阶段状态机 + Playing tick”两层）

#### Java 的“阶段状态机”（对应 C++ `Check*Timeout + SetBattleState(...)`）
- `scene-server/.../battle/service/BattleService.java`
  - `processBattleHeartbeat()`：扫描全部 battle，推进阶段
  - `handleSelectHeroPhase(...)`：`SELECTING_HERO -> LOADING`
  - `handleLoadingPhase(...)`：`LOADING -> IN_PROGRESS`
  - `markPlayerLoadComplete(...)`：事件驱动推进 `LOADING -> IN_PROGRESS`

#### Java 的“战斗线程 / tick 循环”（对应 C++ `DoPlayHeartBeat(...)`）
- `scene-server/.../battle/manager/BattleSession.java`
  - 每个 battle 一个虚拟线程
  - `startBattle()` 只把状态置为 `IN_PROGRESS`
  - `updateBattleState()` 目前为占位（需要逐步填充）

**重要差异**：
- C++：状态推进和“生成与入场/Playing tick”都在 `CSSBattle` 的心跳里闭环。
- Java：阶段推进在 `BattleService`，Playing tick 在 `BattleSession`；因此必须在阶段切换点补齐“生成与入场”，并显式启动 tick（前序已修复启动 tick）。

---

### 协议基线（Java proto）
- `java_last-war/common/src/main/proto/GSToGC.proto`
  - `BattleStateChange`：`msgId=10`（`BattleState` 枚举：`selecthero=2/loading=3/playing=4/finish=5`）
  - `GOAppear`：`msgId=12`（对象出现：英雄/NPC 出生点、阵营、hp/mp、objguid 等）
  - `NotifyHPInfo`：`msgId=34`
  - `NotifyMPInfo`：`msgId=35`
  - `NotifyHeroInfo`：`msgId=36`
  - `BattleFinish`：`msgId=40`

---

## 移植路线：阶段 ABCD（先可跑，再逐步对齐 C++）

### 阶段 A：补齐“生成与入场”（对应 C++ `CSSBattle::CheckLoadingTimeOut` 的一次性动作）
**目标**：当 Java 进入 `LOADING -> IN_PROGRESS` 时，完成最小闭环：
- 为每个玩家生成 battle 内英雄实体（`objguid`）
- 下发 `GOAppear(12)`（至少包含 hero 的 objguid / heroTypeId / 阵营 / 坐标 / 朝向 / hp/mp）
- 下发 `NotifyHPInfo/NotifyMPInfo/NotifyHeroInfo`（必要时）

**Java 入口点（必须统一/幂等）**：
- `BattleService.handleLoadingPhase(...)`
- `BattleService.markPlayerLoadComplete(...)`

**实现原则**：
- 用 `@Transient` 标志保证“只 bootstrap 一次”（避免重复发 appear）
- 使用现有 `broadcastToBattle(...)`（SSToGS.OrderPostToGC）实现向战斗内所有 GC 推送

### 阶段 B：收敛阶段状态机与“单一真相”
**目标**：把 `SELECTING_HERO/LOADING/IN_PROGRESS/FINISHED` 的推进收敛到一个入口，保证：
- 任何路径进入 `IN_PROGRESS` 都会：
  1) 广播 battle state change
  2) bootstrap（阶段 A）
  3) `BattleSession.startBattle()`
- 统一对齐 `BattleStateChange.state` 的值（最终建议对齐 proto：playing=4；当前为兼容 robot 可能暂用 5）

### 阶段 C：实现 Playing tick（从“能收消息”到“世界会动”）
**目标**：将 `BattleSession.updateBattleState()` 从占位实现为固定步长 tick：
- 固定 tick（例如 50ms），不要依赖“队列为空才 sleep”
- 每 tick：drain 一批输入消息（上限）→ 执行 `battleEngine.tick(delta)` → 按频率广播同步（位置/状态）
- 首先支持 robot 当前会发的：`AskMovePos(16409)`、`AskUseSkill(16395)` 的最小闭环（即使先只做日志/状态更新）

### 阶段 D：刷怪/AI/胜负与清理（对应 C++ playing 后半段）
**目标**：逐步补齐：
- 刷怪与 AI（可先静态 NPC）
- 胜负判定（时间到/基地/推塔等）
- 下发 `BattleFinish(40)`，并清理 battle/session 数据结构

---

### 验证清单（all-in-one + robot-client）
- **阶段 A 验证**：进入 `IN_PROGRESS` 后，`scene-server.log` 可看到“bootstrap done / GOAppear sent”；客户端侧（或 robot-client）能收到 `msgId=12`（若 robot-client 增加反序列化器与 handler）。
- **阶段 C 验证**：robot-client 进入战斗场景后持续发送 move/skill，scene-server 在 tick 内能消费并产生可观测状态变化（日志/同步包）。

---

### 备注：为什么要这样拆分
- C++ 的 `CSSBattle` 同时承担“阶段推进 + 世界 tick”，Java 目前拆成了 `BattleService`（阶段）+ `BattleSession`（线程/tick）。
- 因此 Java 必须把 C++ `CheckLoadingTimeOut()` 的“一次性生成与入场”放到 `LOADING -> IN_PROGRESS` 的切换点，否则客户端永远看不到对象出现、战斗也缺少世界初始化。

# 02-Battle主循环 CS 侧建战状态机（Wait → Async → Play）

> 沉淀日期：2026-11-01
> 关联 change：`align-cpp-battle-state-progression`
> 性质：**考古 + 已实施回写**。C++ 侧为只读考古（行号全部 `grep -n` 实测）；Java 侧为已落地代码的落点登记，本文档不改动任何 Java 代码。
> 关联文档：`02-Battle主循环-battleId来源与CS-SS对账.md` §13.10.4、`08-Java迁移代码对照表.md` §2.1。

---

## 背景与范围

匹配成局后，CS（CentralServer）要把这批玩家交给 SS（SceneServer）开战。这个交接**不是原子操作**：

1. CS 先造 `battleId`、把玩家塞进 `CCSBattle`；
2. CS 向 SS 下发 `CSToSS::CreateBattle`；
3. SS 建战成功后回 `SSToCS::CreateBattleResponse`。

中间这段"消息在路上"的时间窗里，玩家既不算"在等待匹配"，也不算"已在战斗中"。C++ 用一个**四态枚举 `BattleState`** 把这个交接窗口显式建模出来，并且这个状态不只是日志标签——它是**退出/重入/离线处置的真实门禁**（`GetBattleState() < eBattleState_Async` 判据）。

Java 侧在 change `align-cpp-battle-state-progression` 之前**只有 `Wait` 与 `Play` 两个值的枚举定义，主源码零写入点**，即状态机只存在于类型层、不参与运行。本轮先考古 C++ 原型，再登记 Java 的三态推进落点。

本文重点覆盖：

- C++ `BattleState` 四态枚举的**定义位置与语义**
- `CCSBattle::Start()` 在**下发建战之前**的前置推进（`Wait → Async` + 写 `battleId`）
- `CCSBattle::OnCreate()` 在**SS 确认成功**后的推进（`Async → Play`）
- `CCSBattle::Abort()` 在**SS 确认失败**后的收口
- 状态作为**门禁**（`< Async` 判据）的三处消费点
- Java 侧三个落点方法与两处**刻意差异**

本文不展开：

- `battleId` 的生成与 CS↔SS 对账（见 `02-Battle主循环-battleId来源与CS-SS对账.md`）
- 建战实例选路 / `ssid` 归属绑定（见 `02-Battle主循环-CS到SS建战实例选路与归属绑定.md`）
- `SynUser_IsOnSS()` 的 Gate 广播细节（属用户同步域，本 change 未实现，见【待确认】）
- SS 侧 `CSSBattle` 的初始化主链（见 `02.1.1-Battle主循环-CreateBattle到CSSBattle初始化主链.md`）

---

## 结论摘要

- **C++ 用 `BattleState`（Free / Wait / Async / Play）把"CS→SS 交接窗口"显式建成一态**，定义在 `CentralServer/CSBattleMgr/CSUser.h:18-24`，挂在 `CCSUserBattleInfo` 上，随 `CCSUser` 走，不随 `CCSBattle` 走。
- **推进发生在两个不同的时刻、两个不同的函数里**：`Start()` 在下发 `CreateBattle` **之前**把玩家置 `Async` 并写入 `battleId`；`OnCreate()` 在收到 SS **成功回执**后把玩家置 `Play`。中间态 `Async` 就是"已发出、未确认"。
- **失败路径不走状态推进，而是 `Abort() + erase + delete`**：`CCSBattleMgr::OnMsgFromSS_CreateBattleResponse` 在 `rst()` 为假时直接销毁战斗对象，玩家由 `Abort()` 里的 `Clear(1)` 打回 `Free/Free`。
- **状态是门禁，不只是标记**：`CSBattleRoom.cpp:32`、`CSUser.cpp:1207`、`:1235` 三处用 `GetBattleState() < eBattleState_Async` 决定"这个玩家还是不是 CS 管的"。**`Async` 是这条判据的分水岭**：一旦越过，玩家归属就切给 SS 了。
- **Java 侧已落地三条推进/回滚方法**（`markPlayersAsync` / `markPlayersInBattle` / `rollbackPlayersToLobby`），但有**两处刻意差异**（发送失败回滚是 C++ 没有的补齐；C++ 的 `Assert` 降级为 warn/debug），另有**一处本文档新发现的非刻意差异**（回滚目标态不同），见【待确认】。

---

## 关键类与职责

### 1. `CCSUserBattleInfo`（C++ `CentralServer/CSBattleMgr/CSUser.h`）

- **职责**：玩家的战斗归属快照，持有 `mBattleType` / `mBattleState` / `mBattleId` / `mBattleGrpId` 四个字段（`CSUser.h:81-84`）。
- **生命周期挂在 `CCSUser` 上**，通过 `GetUserBattleInfoEx()` 取到。这意味着**状态是玩家级、不是战斗级**：战斗对象被 `delete` 后，玩家状态仍需单独收口。
- **写入原语只有四个**（`CSUser.h:58-79`）：
  - `Clear(int reason)` `:58-65`：一次性打回 `Type=Free` / `State=Free` / `battleId=0` / `grpId=0`，带 `reason` 便于日志归因。
  - `ChangeTypeWithState(type, state=Free)` `:66-70`：断言 `type != Free`，改类型 + 改状态。
  - `ChangeState(state)` `:71-73`：只改状态。
  - `ChangeBattleID(battleid)` `:74-76`：只改战斗 ID。
- **边界**：析构函数 `:48-51` 断言 `mBattleType == Free && mBattleState == Free`，即**玩家对象销毁前必须已归零**，这是整个状态机的硬约束。

### 2. `CCSBattle`（C++ `CentralServer/CSBattleMgr/CSBattle.cpp`）

- **职责**：单场战斗的 CS 侧容器，持有 `m_UserMap`（seat → `CCSUser*`）、`m_BattleID`、`m_n32SSID`、`m_Type`、`m_ifAsync`。
- **三个与本主题相关的成员函数**：
  - `Start()` `:90`：下发建战请求，内含状态前置推进。
  - `OnCreate()` `:223`：SS 确认成功后的推进。
  - `Abort()` `:212`：建战失败后的玩家收口。

### 3. `CCSBattleMgr`（C++ `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp`）

- **职责**：战斗表 `m_cAllBattleMap` 的持有者与 SS 回执的总入口。
- **`OnMsgFromSS_CreateBattleResponse` `:52-73`**：按 `rst()` 二分支，成功 → `OnCreate()`，失败 → `Abort() + erase + delete`。

### 4. Java 侧：`BattleManager` / `MatchmakingService` / `CreateBattleResponseHandler`

- `BattleManager`（`central-server/.../battle/BattleManager.java`）：新增三个 public 推进方法与一个 private 遍历器。
- `MatchmakingService`（`central-server/.../service/MatchmakingService.java`）：`sendCreateBattleToScene(...)` 在下发前调用推进、在三条失败出口调用回滚。
- `CreateBattleResponseHandler`（`central-server/.../handler/CreateBattleResponseHandler.java`）：由"只打日志"改为按 `rst` 二分支委托。

---

## 核心函数与调用链

### 1. 主链 A：下发建战**之前**的推进（`Wait → Async`）

```
CCSBattleMgr 建战入口（匹配 / 房间 / 引导）
  → CCSBattle 构造 + GenerateBattleID()
  → CCSBattle::Start()                          CSBattle.cpp:90
      ├─ 装配 seat / AI / 配置快照
      ├─ 逐玩家循环                              CSBattle.cpp:121-130
      │    ├─ Assert(gAllUserInSS 无此 GUID)      CSBattle.cpp:123
      │    ├─ gAllUserInSS.insert(...)            CSBattle.cpp:124
      │    ├─ Assert(type != eBattleType_Free)    CSBattle.cpp:125
      │    ├─ Assert(state == eBattleState_Wait)  CSBattle.cpp:126
      │    ├─ ChangeState(eBattleState_Async)     CSBattle.cpp:127
      │    ├─ ChangeBattleID(m_BattleID)          CSBattle.cpp:128
      │    ├─ SynUser_IsOnSS()                    CSBattle.cpp:129
      │    └─ (非 Room) PostMsgToGC 座位信息      CSBattle.cpp:130
      └─ 构造并发送 CSToSS::CreateBattle
```

说明：

- **顺序不可交换**：`ChangeState(Async)` 与 `ChangeBattleID(...)` 都在**构造 `OrderCreateBattle` 之前**完成。也就是说，报文还没发出去，玩家就已经是 `Async` 了。
- `Assert(state == Wait)` 是**前置门禁**：只有"已匹配、等待战场分配"的玩家才能进入交接窗口。这条断言同时解释了为什么 `BattleMatcher` 侧要让 `UserRemoveTeam` 用 `state != Wait` 拒绝（`CMatchMgr.cpp:58`）——退出窗口在建战下发那一瞬间就关闭了。
- `gAllUserInSS`（`CSBattle.cpp:123-124`）是与状态机并行的**另一套判重集合**，本轮不展开。

### 2. 主链 B：SS 确认**成功**（`Async → Play`）

```
SS 建战完成
  → SSToCS::CreateBattleResponse(rst=true)
  → CCSBattleMgr::OnMsgFromSS_CreateBattleResponse    CSBattleMgr_SSMsg.cpp:52
      ├─ ParseProtoMsg                                 :54
      ├─ GetBattle(battleid)，空则 Assert(false) 返回  :58-62
      └─ if (rst())                                    :63
           └─ pBattle->OnCreate()                      :64
                ├─ m_ifAsync = false                   CSBattle.cpp:225
                └─ 逐玩家循环                           CSBattle.cpp:227-232
                     ├─ Assert(type != Free)            :229
                     ├─ Assert(state == Async)          :230
                     └─ ChangeState(eBattleState_Play)  :231
```

说明：

- `OnCreate()` **第一步就把 `m_ifAsync = false`**（`:225`），这是战斗级的"异步窗口已关闭"标记；随后才逐玩家推进。
- `Assert(state == Async)` `:230` 是**后验门禁**：确保只有走过主链 A 的玩家才会被推进到 `Play`。
- 成功分支**不调用** `Abort()`，战斗对象继续留在 `m_cAllBattleMap` 里，等待 `FinishBattle`。

### 3. 主链 C：SS 确认**失败**（销毁 + 归零）

```
SSToCS::CreateBattleResponse(rst=false)
  → CCSBattleMgr::OnMsgFromSS_CreateBattleResponse    CSBattleMgr_SSMsg.cpp:52
      └─ else                                          :66
           ├─ pBattle->Abort()                         :67
           │    └─ 逐玩家 Clear(1)                     CSBattle.cpp:215-219（Clear 调用 :217）
           ├─ m_cAllBattleMap.erase(battleid)          :68
           └─ delete pBattle                           :69
```

说明：

- 失败分支**没有任何"改状态"调用**，而是走 `Clear(1)` —— 把 `Type` 和 `State` **一起**打回 `Free`，并清零 `battleId` / `grpId`（`CSUser.h:58-62`）。
- 顺序是 `Abort()` → `erase` → `delete`：先收口玩家，再摘表，最后释放。
- 注意 `CCSBattle` 在 `delete` 之后 `pBattle = NULL` 只是局部置空（`:70`），对已 `erase` 的 `m_cAllBattleMap` 无影响。

### 4. 门禁链：`< Async` 的三处消费

```
CSBattleRoom::RemovePlayer(...)        CSBattleRoom.cpp:32   if (state < Async) Clear(6)
CCSUser 重登录分支                      CSUser.cpp:1207       if (state < Async) { /* 由 CS 管理 */ }
CCSUser 离线分支                        CSUser.cpp:1235       if (state < Async) { switch(type) ... }
```

说明：

- 这三处的共同语义是：**`state < Async` ⇒ 玩家还归 CS 管，CS 可以自行摘队/清房/清匹配；`state >= Async` ⇒ 玩家已经交给 SS 了，CS 不能再动，只能等 SS 的 `FinishBattle` / 离线通知来收口**。
- 因为枚举顺序是 `Free(0) < Wait(1) < Async(2) < Play(3)`，**`< Async` 等价于 `Free || Wait`**。
- 这正是 `Async` 这一态存在的**全部理由**：如果没有它，`Wait` 与 `Play` 之间就没有"已交出但未确认"的过渡，CS 会在消息往返期间错误地认为自己还能摘玩家。

---

## 算法语义 / 技术细节

### 1. 四态枚举与顺序依赖

| 值 | 枚举名 | C++ 位置 | 语义 |
|---|---|---|---|
| 0 | `eBattleState_Free` | `CSUser.h:20` | 空闲：在大厅，未参与对局 |
| 1 | `eBattleState_Wait` | `CSUser.h:21` | 等待：已匹配，等待战场分配 |
| 2 | `eBattleState_Async` | `CSUser.h:22` | 异步中：跨服消息往返途中 |
| 3 | `eBattleState_Play` | `CSUser.h:23` | 战斗中：已进入 SS 的 `CSSBattle` |

- 枚举定义块为 `CSUser.h:18-24`（`enum BattleState` 声明 `:18`，四个值 `:20-23`）。
- **顺序是语义的一部分**：`< eBattleState_Async` 判据依赖 `Free/Wait` 排在 `Async` 之前。移植时**只能追加在尾部，不能重排**。
- 与之并列的 `BattleType` 枚举在 `CSUser.h:10-16`（`Free/Room/Match/Guide1/Guide2`），注意两个枚举**都有 `Free`，但含义不同**：`Type=Free` 是"不在任何对局形态里"，`State=Free` 是"在大厅"。

### 2. 状态推进的三个不变量

1. **`Wait` 是 `Async` 的唯一前驱**：`CSBattle.cpp:126` 的 `Assert(state == Wait)` 把入口钉死。其它任何状态进入建战都属编程错误。
2. **`Async` 是 `Play` 的唯一前驱**：`CSBattle.cpp:230` 的 `Assert(state == Async)` 把出口钉死。SS 不可能凭空收到一个 `Wait` 玩家的建战成功回执。
3. **`battleId` 与 `Async` 同时写入**：`CSBattle.cpp:127-128` 相邻两行，顺序固定。这保证了"玩家是 Async"与"玩家身上带合法 battleId"是**同一个事实**，后续 `GetBattle(battleid)`（`:58`）才能反查到战斗。

### 3. Java 落点（已实施）

| Java 方法 | 文件与行 | 行为 | C++ 对应 |
|---|---|---|---|
| `markPlayersAsync(battleId)` | `BattleManager.java:361-371` | 前置非 `Wait` 记 **warn**；`changeState(Async)` + `changeBattleId(battleId)` | `CSBattle.cpp:125-128` |
| `markPlayersInBattle(battleId)` | `BattleManager.java:378-387` | 前置非 `Async` 记 **debug**；`changeState(Play)` | `CSBattle.cpp:230-231` |
| `rollbackPlayersToLobby(battleId)` | `BattleManager.java:395-401` | `changeTypeWithState(Match, Wait)` + `changeBattleId(0)` | `CSBattle.cpp:217`（`Clear(1)`，见【待确认】第 1 条） |
| `forEachBattleInfo(battleId, action)` | `BattleManager.java:409-425` | 战斗不存在 / `userService == null` / 玩家 ID 非法 / 玩家信息不可得 → **跳过不抛** | C++ 无（无此防御） |

调用点：

- `MatchmakingService.sendCreateBattleToScene(...)`：`markPlayersAsync` 在 **`:726`**，位于实例选路（`:731+`）与实际发送（`:744` / `:760`）**之前**——**时序与 C++ 一致**。
- 同方法三条失败出口全部 `rollbackPlayersToLobby`：选不到可用实例 `:739`、定向发送异常 `:769`、退回按服务类型发送失败 `:753`（私有包装 `:792-796`）。
- `CreateBattleResponseHandler`：`rst=true` → `markPlayersInBattle` `:50`；`rst=false` → `rollbackPlayersToLobby` `:52` + `destroyBattle` `:53` + warn `:54`。**对应 C++ 的 `OnCreate()` / `Abort()+erase+delete` 二分支**。

测试：`central-server/src/test/.../battle/BattleManagerBattleStateProgressionTest.java`（5 用例：Async+battleId `:35`、Play `:50`、回滚归零 `:65`、战斗不存在不动 `:79-81`、玩家信息不可得不抛异常 `:94-96`）。

### 4. 两处刻意差异（change 内已决策，非遗漏）

1. **发送失败回滚是 Java 侧补齐，C++ 无对应物。**
   C++ 的 `PostMsgToSS` 是**同步发送、无失败返回分支**——发不出去就是发不出去，`Start()` 里 `Async` 已经置上，只能等 SS 回执或永不回执。
   Java 的定向发送（`NetUtils.sendServerMessage`）与按服务类型发送（`trySendMsg`）**都有失败返回值**，若不在这些分支回滚，玩家会**永久卡在 `Async`**——既过不了 `< Async` 门禁（CS 不再管他），又永远等不到 `Play`。故补 `rollbackPlayersToLobby`。
2. **C++ 的 `Assert` 在 Java 降级为 warn / debug。**
   `markPlayersAsync` 用 **warn**（前置态异常意味着调用方编排有问题，需要人看见），`markPlayersInBattle` 用 **debug**（回执乱序/重复在实践中更常见，避免刷屏）。目的是避免异常输入直接中断建战流程。

---

## 为什么这样设计

### 1. 为什么要单独造一个 `Async` 态，而不是用布尔位

- **状态是玩家级的，不是战斗级的。** `CCSBattle` 可以被 `delete`，但 `CCSUser` 还在。必须有一个挂在玩家身上的持久标记来回答"这个人现在归谁管"。
- **需要被多处消费，而不是一处。** 退出房间、离线、重登录三个互不相邻的模块都要问同一个问题。用一个可比较的枚举值 + `< Async` 判据，比散落三个布尔位更容易保持一致性。
- **交接窗口客观存在且不可消除。** 只要 CS→SS 是跨进程异步调用，就必然存在"已发出、未确认"。把这个窗口**显式建成一态**（而不是隐式靠"battleId 非零"之类的旁证推断）可以让门禁判据收敛到一行。

### 2. 为什么推进放在 `Start()` 里而不是放在报文构造成功之后

- `Start()` 是**唯一**一个"所有玩家都已确定、battleId 已生成、且还没有任何玩家被交给 SS"的时点。放在这里可以一次性批量推进，避免"部分玩家推进、部分没推进"的中间态。
- 放在**下发之前**（而非等回执）是为了让**门禁尽早关闭**：从这一刻起，CS 侧任何"摘玩家"的操作都会因为 `< Async` 判据失败而自动退让，不需要在建战链路里逐个加保护。

### 3. 为什么失败分支用 `Clear(1)` 而不是 `ChangeState(Wait)`

- 建战失败意味着**这次匹配/开房整体作废**，玩家应当回到大厅重新走流程，而不是留在匹配态等一个已经不存在的战斗。
- `Clear` 同时清 `Type` / `State` / `battleId` / `grpId` 四个字段，保证不留残值；`reason=1` 让日志可归因。
- 与 `CCSUserBattleInfo` 析构断言（`:49-50` "销毁时必须 Free/Free"）形成闭环：**只有 `Clear` 过的玩家才能安全销毁**。

---

## 优点 / 局限 / 坑点

### 优点

- 一个枚举 + 一行 `< Async` 判据，覆盖了退出、离线、重登录三条互不相干的门禁链路，一致性成本低。
- `Assert` 前置 + `Assert` 后验把 `Wait → Async → Play` 钉成**唯一合法路径**，任何跳态都会在研发期暴露。
- 状态挂在玩家上而非战斗上，战斗对象销毁后状态语义依然成立。

### 局限

- **`Async` 没有超时兜底**：只要 SS 不回执，玩家就永远停在 `Async`。C++ 侧未见针对该态的定时器（本轮未穷尽检索，见【待确认】第 3 条）。
- **`Assert` 的线上行为不确定**：若 `Assert` 在 release 构建下被剥离，则跳态会静默通过，状态机的"钉死"保证只在研发期有效。
- 状态与 `gAllUserInSS` 集合是**两套并行判重**，无交叉校验；任一侧漏更新都不会被立刻发现。

### 迁移时最容易踩的坑

1. **枚举顺序不能重排。** `< Async` 是硬编码的序号比较，插入新值或调整顺序会静默反转三处门禁的语义。
2. **推进必须发生在下发之前。** 放在"构造报文成功之后"或"收到回执之后"都会让门禁窗口错位；放在回执之后则 `Async` 态完全失去意义。
3. **`battleId` 必须与 `Async` 同批写入。** 只改状态不写 ID，后续 `GetBattle(battleid)` 会反查落空（C++ 直接 `Assert(false)` 返回，Java 则是静默跳过）。
4. **失败分支要连 `Type` 一起收口。** 只把 `State` 改回 `Wait` 而保留 `Type=Match`，玩家会在匹配域里带着一个已被销毁的战斗残影。
5. **`Async` 卡死的代价高于其它态。** 它同时绕过了 CS 的所有摘人门禁，又没进入 SS 的任何管理面，是"两不管"状态；任何有失败返回值的发送路径都必须显式回滚。

---

## Java 迁移提示

1. **保住哪层语义**
   - 保住 `Wait → Async → Play` 的**唯一合法路径**与"推进在下发之前"的**时序**。
   - 保住 `< Async` 判据的**语义等价物**：Java 侧凡是要判断"这个玩家还归 CS 管吗"的地方，都应复用同一判据，而不是各写一份 `state == Wait` 之类的近似条件。
   - 保住 `battleId` 与 `Async` 的**同批写入**。
   - 保住枚举**顺序**：新状态只能追加到 `Play` 之后。
2. **允许工程化调整的点**
   - `Assert` → warn / debug（本 change 已做，且按"严重程度"分了级）。
   - 遍历时的防御性跳过（战斗不存在、玩家信息不可得）——C++ 无此防御，Java 加上是合理的健壮性增强，不改变正常路径语义。
   - 有失败返回值的发送路径补回滚——C++ 因同步发送而无此需求，Java 的补齐是必要的。
3. **优先补哪些回归**
   - `markPlayersAsync` 后 `state == Async && battleId == 传入值`（已补）。
   - `markPlayersInBattle` 后 `state == Play`（已补）。
   - 回滚后 `battleId == 0`（已补）。
   - 战斗不存在 / 玩家信息不可得时**不抛异常**（已补）。
   - **尚未补**：`sendCreateBattleToScene` 返回 false 时玩家确实回到 `Wait`（目前只测了 `BattleManager` 层，未测 `MatchmakingService` 链路，见【待确认】第 4 条）。

---

## 【待确认】

> 以下条目本轮**未收敛**，不作为结论使用。

1. **回滚目标态（本轮新发现，随后已由主 agent 决策并对齐 C++，非遗留差异）。**
   初版 Java `rollbackPlayersToLobby` 用 `changeTypeWithState(Match, Wait)` + `changeBattleId(0)`；
   C++ `Abort()` 用的是 `Clear(1)`（`CSBattle.cpp:217`），即 **`Type=Free` + `State=Free` + `battleId=0` + `grpId=0`**。
   **处置（2026-11-01）**：改为 `info.clear(1)`，与 C++ `Abort()` 完全一致；同时消除了 `Match` 硬编码
   ——房间战 / 引导战复用同一出口时不再被误改成匹配态。delta spec 场景同步改为「空闲 / 空闲」。
   方法名随之由 `rollbackPlayersToWait` 改为 `rollbackPlayersToLobby`（回大厅语义）。
2. **Java 源码注释里的 C++ 行号与实测有 1 行偏差（已由主 agent 修正注释）。**
   `BattleManager.java:357` 写 `CSBattle.cpp:120-127`（实测状态块 `:121-130`，`ChangeState(Async)` `:127`、`ChangeBattleID` `:128`）；
   `BattleManager.java:390` 与 `CreateBattleResponseHandler.java:45` 写 `CSBattleMgr_SSMsg.cpp:62-65`（实测失败分支 `:66-71`）；
   `MatchmakingService.java:724` 同样写 `:120-127`；
   `BattleState.java:4` 写 `CSUser.h:16-21`（实测 `enum BattleState` `:18-24`，四值 `:20-23`）。
   不影响逻辑，但会误导后续按注释检索的人。
3. **`Async` 无超时兜底。** 本轮未检索到 C++ 侧针对 `eBattleState_Async` 的定时器或扫描逻辑（只确认了 `OnFinish` 会 `Clear(2)`，`CSBattle.cpp:249`）。若 SS 永不回执，C++ 玩家是否永久卡死**未确认**；Java 侧目前同样无超时。
   （2026-11-01 已实施：change `add-async-state-timeout-guard`，见下文《Async 超时兜底（C++ 无此能力，刻意补齐）》——C++ 缺口已核实为真实缺陷，Java 侧已补 30 秒超时兜底。）
4. **`MatchmakingService` 链路缺端到端回归。** `BattleManagerBattleStateProgressionTest` 只覆盖 `BattleManager` 三个方法的直接行为，**未覆盖**"`sendCreateBattleToScene` 返回 false ⇒ 玩家回到 `Wait`"这条链路。
5. **`SynUser_IsOnSS()` 未实现。** C++ 在 `CSBattle.cpp:129`（建战前）与 `:250`（`OnFinish`）都调用它向 Gate 广播"该用户已在 SS"。Java 未实现，属用户同步域。对重入/退出门禁的实际影响**未验证**。
6. **房间战与引导战入口未核对。** 本轮只核对了匹配链路（`MatchmakingService` → `sendCreateBattleToScene`）。C++ 的房间建战（`CSBattleMgr_AskHandler.cpp:280`）与引导建战（`CSUserMgr_GCGuideMsg.cpp:87`）是否同样经过 `CCSBattle::Start()` 从而共享这套状态机，**未追**；Java 侧引导战 CS 入口本身也尚未建立。

---

## Async 超时兜底（C++ 无此能力，刻意补齐）

> 补充日期：2026-11-01
> 关联 change：`add-async-state-timeout-guard`（已实施，未归档）
> 性质：**C++ 缺口考古 + Java 已实施回写**。C++ 侧为只读考古（行号全部 `grep -n` 实测，检索已排除 `CommonCPlus/` 与 `ThirdFunc/`）；Java 侧为工作区现状登记，本节不改动任何 Java 代码。

### 1. C++ 缺口的三条证据（本轮实测）

上文【待确认】第 3 条提出的「`Async` 无超时兜底」本轮已核实为 **C++ 的真实缺陷**，不是检索不全：

| # | 事实 | 源码定位（`grep -n` 实测） |
|---|---|---|
| 1 | `m_ifAsync` **全库只有一处写入，且是 `false`**：`CCSBattle::OnCreate()` 收到 SS 成功回执后 `m_ifAsync = false`。声明处 `CSBattle.h:25` 无初值、构造函数体内也没有初始化 ⇒ **该标志从未被置 true**，`IfAsync()` 不可能返回 true | 唯一赋值 `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:225`；声明 `CSBattle.h:25`；访问器 `CSBattle.h:38` |
| 2 | `IfAsync()` **唯一消费点是统计**，完全不参与控制流：`pBattle->IfAsync()?csNum++:ssNum++`，只把战斗数按「在 CS / 在 SS」二分类上报 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_RCMsg.cpp:26` |
| 3 | CS 侧 **没有任何针对 Async 态的定时器或扫描**：CSBattleMgr 域内 `AddTimer` 只有三处注册（匹配器 `CCSMatchMgr::Update`、`CCSKernel::ProfileReport` 5s、`CCSUser::CheckDbSaveTimer`），均与建战交接窗口无关；`m_BattleTimer.Run()` 只在 CS 主线程循环里跑心跳（ping / profile 上报） | 定时器注册 `CSBattleMgr.cpp:30`、`CSKernel.cpp:170`、`CSUserMgr.cpp:142`；`m_BattleTimer.Run()` `CSKernel_MainThread.cpp:50`（成员声明 `CSKernel.h:160`） |

补充旁证：`eBattleState_Async` 全库只有 6 处出现——`CSUser.h:22`（定义）、`CSBattle.cpp:127`（置位）、`CSBattle.cpp:230`（断言）、`CSBattleRoom.cpp:32` / `CSUser.cpp:1207` / `CSUser.cpp:1235`（三处 `< Async` 门禁），**没有任何一处与超时或清理相关**。

**结论口径：这是刻意补齐，不是复刻。** 只要 SS 不回 `CreateBattleResponse`，C++ 玩家就永久停在 `Async`——CS 因 `< Async` 门禁不再管他，SS 又从未接管，是彻底的「两不管」；Java 侧若不补，同样卡死。

### 2. Java 落点（工作区现状，行号实测）

| Java 落点 | 文件与行 | 行为 |
|---|---|---|
| `Battle.asyncSinceMillis` | `central-server/.../battle/model/Battle.java:54`（getter `:87`、setter `:96-98`） | `Long`，**null = 不在异步态**；Javadoc 注明「C++ 侧无此兜底，属刻意补齐」（`Battle.java:52`） |
| `markPlayersAsync` 写时刻 | `BattleManager.java:387-390` | 逐玩家推进 `Async` + 写 `battleId` 之后 `battle.setAsyncSinceMillis(System.currentTimeMillis())` |
| `markPlayersInBattle` 清时刻 | `BattleManager.java:407-411` | 进入 `Play` 后置 **null**（源码注释即「避免超时兜底误伤」） |
| `rollbackExpiredAsyncBattles()` | `BattleManager.java:435-454`（public，供定时任务与测试调用） | 遍历 `battleMap.keySet()` 副本：`asyncSinceMillis == null` → 跳过；`stayed < 阈值` → 跳过；超时 → warn `[BATTLE_FLOW] Async state timeout, rollback: battleId={}, stayedMillis={}` → `rollbackPlayersToLobby(battleId)` → `destroyBattle(battleId)` |
| 阈值字段 | `BattleManager.java:76-77` | `@Value` 绑定 `lastwar.battle.async-timeout-millis`，默认 `DEFAULT_ASYNC_TIMEOUT_MILLIS = 30_000`（`:74`）；`asyncTimeoutMillis > 0` 才生效，否则回退默认（`:436`） |
| 扫描周期常量 | `BattleManager.java:80` | `ASYNC_GUARD_INTERVAL_MILLIS = 5_000` |
| 任务句柄 | `BattleManager.java:71` | `private ScheduledFuture<?> asyncGuardTask;`（注释「Async 态超时兜底任务（C++ 无此兜底，属刻意补齐）」`:70`） |
| `@PreDestroy` 取消 | `BattleManager.java:96-99` | `asyncGuardTask.cancel(false)` + 置 null |
| 回归测试 | `central-server/src/test/.../battle/BattleManagerAsyncTimeoutTest.java` | 4 用例：Async 时刻生命周期（`:31`）/ 超时回滚 + 销毁（`:46`）/ 未超时不动（`:63`）/ 非异步态不受影响（`:78`） |

### 3. 阈值与周期

- **阈值 30 秒**：自 `markPlayersAsync` 写入时刻起算，停留超过 30s 仍未进入 `Play` 即判定为「SS 未签收」。
- **扫描周期 5 秒**：真实回收时刻 = 下一次扫描命中，即落在 **[30s, 30s + 5s + 执行耗时)** 区间；设计上不追求精确到点，只要求「最终一定回收」。
- **可配置且有下限保护**：`lastwar.battle.async-timeout-millis` 覆盖；非正数 / 配置缺失时回退 30s 默认（`BattleManager.java:436`），避免配成 0 后把所有 Async 战斗瞬间清空。
- **进入 `Play` 即摘钩**：`asyncSinceMillis` 置 null 是唯一的「取消超时」手段，与玩家状态推进同源——C++ 侧没有这个字段，故这是纯 Java 的管理面。

### 4. 推进点顺序修正（原因与落点）

| 项 | 内容 |
|---|---|
| 问题 | `markPlayersAsync` 按 `battleId` 查 `battleMap`（`BattleManager.java:464`），而战斗是 **`registerBattleSnapshot` 之后才进表**。原先该调用放在 `sendCreateBattleToScene` **内部**（旧 `MatchmakingService.java:726`），此刻战斗尚未登记 ⇒ `battleMap.get(battleId)` 为空 ⇒ 玩家推进（`forEachBattleInfo` 静默 return）与 `asyncSinceMillis` 写入（`battle == null` 跳过）**双双空转**，Async 态与本次超时兜底都不会生效 |
| 修正 | 移到 `registerBattleSnapshot`（`:561`）与 `setBattleType`（`:564`）之后 → 现 `MatchmakingService.java:567`；源码注释已写明「必须在 registerBattleSnapshot 之后——按 battleId 推进需要战斗已在战斗表里」（`:566`） |
| 连带影响 | 三条失败出口（无可用实例 / 按服务类型发送失败 / 定向发送异常）都在 `sendCreateBattleToScene` **返回 false 之前**退出（`:557-559`），此时尚未推进 ⇒ 其 `rollbackPlayersToLobby` 变为 **no-op**，仅作防御保留（change `tasks.md` 3.2 已按此决策）。真正会留下 Async 残留的只剩「发送成功、SS 永不回执」，正是本兜底的目标场景 |

### 5. 【待确认】（本节）

> 以下条目本轮**未收敛**，不作为结论使用；第 1、2 条为本轮新发现的越界问题，已上报主 agent，本节未改动任何 Java 代码。

1. **【已解除 2026-11-01】周期任务注册。** 初稿漏了 scheduleWithFixedDelay 赋值，已补（BattleManager.init 内注册到既有 central-battle-manager 调度器，周期 5s）。 `BattleManager.init()`（`BattleManager.java:82-88`）只注册了 `cleanupTask = scheduler.scheduleWithFixedDelay(this::cleanupExpiredBattles, 0, 60_000, ...)`（`:85`）；全库检索 `asyncGuardTask` 只在字段声明 `:71` 与 `@PreDestroy` 取消块 `:96-98` 出现（共 4 行），**没有任何 `scheduleWithFixedDelay` / `scheduleAtFixedRate` 赋值**；`rollbackExpiredAsyncBattles()` 的调用点也只有 `BattleManagerAsyncTimeoutTest.java:54/70/84`，**`src/main` 内零生产调用点**。⇒ 当前代码里这条兜底**不会自行运行**，`ASYNC_GUARD_INTERVAL_MILLIS`（`:80`）与 `@PreDestroy` 取消逻辑都是为尚未存在的任务准备的。change `add-async-state-timeout-guard` 的 `tasks.md` 2.3 已勾选但与代码不符，需补齐注册后本节再回写。
2. **【已解除 2026-11-01】推进点回到「发送前」。** 改用双参 markPlayersAsync(battleId, playerIds) 在下发前推进（MatchmakingService 下发前调用），登记后再按 battleId 调用一次补写 asyncSinceMillis，与 C++ CSBattle.cpp:121-130 的「推进必须在下发之前」一致。 修正后 `markPlayersAsync` 在 `:567`，而实际下发在 `:556` 的 `sendCreateBattleToScene(...)` 内部 ⇒ 与 C++ `CSBattle.cpp:121-130`「推进必须在下发之前」的不变量**相反**，也与本文「迁移时最容易踩的坑」第 2 条冲突。两者都在同一线程同步执行、窗口极窄，但无锁、无顺序保证：若 SS 回执先到，`CreateBattleResponseHandler` 会先调 `markPlayersInBattle`（前置非 Async 只记 debug）把玩家置 `Play`，随后 `markPlayersAsync` 又把玩家推回 `Async` 并写入 `asyncSinceMillis` ⇒ 该战斗只能等 30s 超时兜底回收。需确认是否把推进移回发送之前（那就要解决「战斗尚未进表」——可能需在建战入口先登记骨架战斗对象）。
3. **30 秒默认值是否需按联调数据调整。** 目前没有 CS→SS 建战往返耗时的实测基线；若联调显示 SS 冷启动 / 首战加载经常超过 30s，应上调阈值而不是缩短扫描周期。
4. **SS 若支持「重连补发确认」时是否需要延长保留。** 若未来 SS 侧能在掉线重连后补发 `CreateBattleResponse`，30s 会把仍在建的战斗误回滚；届时需按 SS 实例连接态区分「实例已失联 ⇒ 快速回滚」与「实例在线但未回执 ⇒ 延长保留」。

## 源码定位

### C++ 主干（绝对路径，只读）

| 事实 | 位置 |
|---|---|
| `BattleState` 枚举定义 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUser.h:18-24`（值 `:20-23`） |
| `BattleType` 枚举定义 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUser.h:10-16` |
| `CCSUserBattleInfo::Clear` | `CSUser.h:58-65`（`Type=Free` `:59`、`State=Free` `:60`、`battleId=0` `:61`） |
| `ChangeTypeWithState` / `ChangeState` / `ChangeBattleID` | `CSUser.h:66-70` / `:71-73` / `:74-76` |
| 析构断言（必须 Free/Free） | `CSUser.h:48-51` |
| `CCSBattle::Start()` 函数入口 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:90` |
| **下发前推进（`Wait → Async` + battleId）** | `CSBattle.cpp:121-130`（`Assert type` `:125`、`Assert state==Wait` `:126`、`ChangeState(Async)` `:127`、`ChangeBattleID` `:128`、`SynUser_IsOnSS` `:129`） |
| `CCSBattle::OnCreate()` 函数入口 | `CSBattle.cpp:223` |
| **回执成功推进（`Async → Play`）** | `CSBattle.cpp:227-232`（`m_ifAsync=false` `:225`、`Assert state==Async` `:230`、`ChangeState(Play)` `:231`） |
| `CCSBattle::Abort()` | `CSBattle.cpp:212-221`（逐玩家 `Clear(1)` `:217`） |
| `OnFinish` 内 `Clear(2)` + `SynUser_IsOnSS` | `CSBattle.cpp:249` / `:250`（循环 `:243-250`） |
| **`OnMsgFromSS_CreateBattleResponse`** | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:52-73` |
| 成功分支 → `OnCreate()` | `CSBattleMgr_SSMsg.cpp:63-65`（调用 `:64`） |
| 失败分支 → `Abort()` + erase + delete | `CSBattleMgr_SSMsg.cpp:66-71`（`Abort` `:67`、`erase` `:68`、`delete` `:69`） |
| 战斗不存在时 `Assert(false)` | `CSBattleMgr_SSMsg.cpp:59-62` |
| 门禁消费点 1：退出房间 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleRoom.cpp:32`（`Clear(6)` `:34`） |
| 门禁消费点 2：重登录分支 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUser.cpp:1207` |
| 门禁消费点 3：离线分支 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUser.cpp:1235`（`switch(type)` `:1238`） |
| 匹配域同源门禁（`state != Wait` 拒绝） | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchMgr.cpp:58` |
| 匹配域入队门禁（`state != Free` 拒绝） | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchList_Nomal.cpp:58` |
| 建战入口门禁（`state != Wait` → `eEC_JustInBattle`） | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:516` |
| `SynUser_IsOnSS` 定义 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUser_MsgPoster.cpp:385` |

### Java 对应面（已实施，本文档未改动）

| 事实 | 位置 |
|---|---|
| `BattleState` 枚举（Free/Wait/Async/Play） | `java_last-war/central-server/src/main/java/com/gzc/just/play/last/war/centralserver/user/BattleState.java:6-16` |
| `markPlayersAsync` | `java_last-war/central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/BattleManager.java:361-371` |
| `markPlayersInBattle` | 同上 `:378-387` |
| `rollbackPlayersToLobby` | 同上 `:395-401` |
| `forEachBattleInfo`（private） | 同上 `:409-425` |
| `resolveBattleInfo`（private，异常吞掉返回 null） | 同上 `:474-482` |
| 下发前 `markPlayersAsync` | `java_last-war/central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingService.java:726` |
| 失败出口 1：无可用实例 | 同上 `:739` |
| 失败出口 2：按服务类型发送失败 | 同上 `:753` |
| 失败出口 3：定向发送异常 | 同上 `:769` |
| 私有回滚包装 | 同上 `:792-796` |
| 回执成功 → `markPlayersInBattle` | `java_last-war/central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/CreateBattleResponseHandler.java:50` |
| 回执失败 → 回滚 + `destroyBattle` | 同上 `:52-54` |
| 回归测试（5 用例） | `java_last-war/central-server/src/test/java/com/gzc/just/play/last/war/centralserver/battle/BattleManagerBattleStateProgressionTest.java` |

---

## 一句话记忆法

> **`Async` 不是"正在异步处理"，而是"人已经交给 SS 了、但 SS 还没签收"——它存在的唯一目的是让 `< Async` 这条门禁在消息往返期间替 CS 挡住所有摘人操作；推进必须在下发之前，`battleId` 必须同批写入，失败必须连 `Type` 一起收口。**

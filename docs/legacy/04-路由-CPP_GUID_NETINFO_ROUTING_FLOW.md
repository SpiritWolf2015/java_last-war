---
status: legacy
owner: lastwar-docs
token: docs
updated: 2026-11-28
---

> 【legacy】本文档为历史原始素材，结论已消化进现行知识库，SHALL NOT 作为设计依据。

# C++ 旧服：以 guid 为稳定 userId 的 netinfo 路由与维护流程（代码逻辑梳理）

> 目标：解释 C++ 服务器为何/如何做到：
> - **以 `guid` 作为稳定用户标识**（不随断线/重连变化）
> - 维护 **`guid -> (GSID, GCNSID)`**（或等价结构）作为可变网络信息（netinfo）
> - 在 **上线 / 离线 / 顶号 / 重连** 事件发生时更新映射
> - Scene/战斗线程在任何时刻都能仅凭 netinfo 可靠回推到客户端（不依赖“最近一次入站 Channel”）

---

## 1. 核心数据结构：`guid` 与 `SUserNetInfo`

### 1.1 `guid`：稳定 userId
- `guid` 用于标识账号/角色（稳定，不因断线重连改变）。
- 业务/战斗层（CS/SS）用 `guid` 作为“谁”的身份键。

### 1.2 `SUserNetInfo`：网络可变键
- 位置：`CommonCPlus/Include/FBAll_Const.h`
- 语义：
  - `n32GSID`：GateServerId（当前用户所在 Gate 实例）
  - `n32GCNSID`：Gate 内部的 GC 会话/连接 id（同一用户重连大概率变化）
- 典型辅助能力：`IsValid()` / `Clear()`（判断/清理 netinfo）

> **关键点**：C++ 把“身份”与“连接”完全解耦：
> - 身份：`guid`
> - 连接：`SUserNetInfo(gsid,gcnsid)`

---

## 2. CS 侧（CentralServer）：netinfo 的权威来源与事件驱动更新

### 2.1 OnOnline：写入新 netinfo + 通知下游
- 位置：`CentralServer/CSBattleMgr/CSUser.cpp`
- 典型逻辑要点：
  1. 校验登录合法性（token/顶号/重连标记等）。
  2. 形成“新连接”的 `SUserNetInfo`（来源是 Gate 上报：`GSID + GCNSID`）。
  3. 将该用户的当前 netinfo 更新为新值（CS 侧持久/内存态）。
  4. **向 SS 下发** “上线” 或 “netinfo 变化” 类型通知（见 2.4）。

### 2.2 OnOffline：清理 netinfo + 通知下游
- 位置：`CentralServer/CSBattleMgr/CSUser.cpp`
- 典型逻辑要点：
  1. 将用户的当前 netinfo 清空（`ClearNetInfo` 或等价过程）。
  2. **向 SS 下发** OneUserOffline（或等价）通知，使 SS 清理反向快表。

### 2.3 KickOutOldUser / NetClash：顶号/连接冲突的 netinfo 迁移
- 位置：`CentralServer/CSBattleMgr/CSUser.cpp`
- 场景：同一 `guid` 出现新的 `(gsid,gcnsid)`，旧连接仍在。
- 典型逻辑要点：
  1. `KickOutOldUser(oldNetInfo)`：向旧 Gate 发送踢线。
  2. 对旧连接走一次 Offline/清理逻辑。
  3. 对新连接走 Online/绑定逻辑。

> **结论**：C++ 的“重连/顶号”并不是 SS 自己猜测，而是 CS 作为权威源，按事件同步所有下游。

### 2.4 CS -> SS：事件通知协议面
- 位置（C++ 对应 Java 协议）：`CSToSS` 类协议
- 关键消息语义（名字可能因工程不同而略有差异）：
  - `OneUserOnline(battleid, userguid, usernetinfo)`：用户上线，携带最新 netinfo。
  - `OneUserOffline(battleid, userguid)`：用户下线。
  - `NotifyUsetNetInfoChange(guid, netinfo)`：用户连接信息发生变化（重连/切 Gate 等）。

---

## 3. SS 侧（SceneServer）：双快表与路由

### 3.1 两张关键映射表
- 位置：`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp`、`SceneServer/SSBattleMgr/SSWorkThreadMgr.*`

1) `m_User2ActorMapByGuid`（稳定表）
- Key：`guid`
- Value：Actor/逻辑对象（战斗线程/场景线程内的玩家实体）
- 作用：业务逻辑永远按 `guid` 找到“这个人”。

2) `m_User2ActorMapByNetInfo`（网络快表）
- Key：`SUserNetInfo(gsid,gcnsid)`（或等价 key）
- Value：同一个 Actor
- 作用：网络入口只拿到 netinfo 时，能够 O(1) 找到该用户 Actor。

### 3.2 OnOnline / OnOffline 在 SS 的落地
- 当 SS 收到 `OneUserOnline`：
  - 更新/创建 `m_User2ActorMapByGuid[guid]`
  - 同时写入/更新 `m_User2ActorMapByNetInfo[netinfo] = actor`
  - 若该 guid 旧 netinfo 仍在 map 中，则先清理旧 netinfo key（避免“旧连接还能命中 actor”）。

- 当 SS 收到 `OneUserOffline`：
  - 从 `m_User2ActorMapByNetInfo` 中移除该 guid 当前 netinfo key
  - Actor 仍可保留（例如战斗内掉线等待重连），但 netinfo 快表必须清理。

### 3.3 网络路由为什么可靠
- **入站（GS -> SS）**：
  - GS 转发会携带 `SUserNetInfo`（至少有 `GCNSID`，并且 SS 能知道来自哪个 GS 连接）。
  - SS 通过 `m_User2ActorMapByNetInfo` 直接找到 actor。

- **出站（SS -> GS -> GC）**：
  - actor 持有/可查到当前 netinfo。
  - SS 组装 `OrderPostToGC(usernetinfo=[(gsid,gcnsid)], othermsgid, othermsg)`
  - 通过 `gsid` 找到对应 Gate 连接，将消息下发到正确 Gate。
  - Gate 再用 `gcnsid` 精确找到客户端连接。

> **关键点**：SS 的任意定时器/战斗推进/广播，完全不依赖“刚收到谁的包”。

---

## 4. 重连（Reconnect）与 battle 内语义

### 4.1 断线后 battle 不立即销毁用户
- C++ 常见做法：
  - Offline 事件只清理 netinfo 快表，让网络层不再命中旧连接。
  - actor 仍保留，并标记离线状态，等待重连。

### 4.2 重连后只更新 netinfo
- CS 触发 `NotifyUsetNetInfoChange` / `OneUserOnline`：
  - SS 将该 guid 的 netinfo 更新为新 `(gsid,gcnsid)`。
  - battle 内 actor 被重新标记为在线/可控。

---

## 5. 对 Java 路由体系的直接启示（本次改造的对齐目标）

要删除 Java 的 `userToGateChannel`（“最近一次入站 Channel”兜底），必须补齐与 C++ 等价的两件事：

1) **稳定身份键**：battle/业务层统一使用 `guid`（而不是 `GCNSID(sessionId)`）。
2) **事件驱动 netinfo 同步**：维护 `guid -> (gsid,gcnid)`，并在 `OneUserOnline/Offline`、`NotifyUsetNetInfoChange`、以及 Gate 侧 `UserOffLine` 等事件更新/清理。

完成后，所有 Scene->Gate->GC 回推只依赖：
- `guid -> (gsid,gcnid)`
- `GateServerManager(gsid -> channel)`

---

## 6. 本次在 Java 工程中的落地清单（实现检查点）

- [ ] battle 内 `BattleUserInfo.userId` 语义改为 `guid`
- [ ] Scene 侧维护并更新 `guid -> (gsid,gcnid)` + `(gsid,gcnid) -> guid`
- [ ] CS->SS handler：`OneUserOnline/Offline`、`NotifyUsetNetInfoChange`
- [ ] GS->SS handler：`UserOffLine`（用于及时清理 netinfo）
- [ ] 所有 `SSToGS.OrderPostToGC` 发送点：构造 `usernetinfo` 必须填 `gcnid`（建议同时填 `gsid`），并按 `gsid` 定向投递到 Gate
- [ ] 删除 `userToGateChannel` 与所有按 Channel 兜底发送分支


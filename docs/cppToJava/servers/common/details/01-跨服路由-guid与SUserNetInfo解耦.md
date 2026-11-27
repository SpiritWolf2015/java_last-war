---
status: current
owner: lastwar-docs
token: all
updated: 2026-11-27
---

# 跨服路由：`guid` 与 `SUserNetInfo` 的身份 / 连接解耦

## 背景与范围

本页把 `docs/cppToJava/network/CPP_GUID_NETINFO_ROUTING_FLOW.md` 中的**稳定 C++ 语义结论**
升级为可复用知识库条目。原报告按批 2 逐篇评估结论删除，评估真源见
`openspec/changes/reorganize-docs-information-architecture/batch2-assessment.md`。

按 `servers/common/00-索引.md`「纯跨服主题落本目录」的约定在此**新建**文档，
不改写原报告；CS 侧事件驱动的权威源部分同时归 `servers/central/`，
SS 侧双快表部分与 `battle/SceneServerAnalysis/` 的消息线程模型互为交叉引用。

## 结论摘要

1. C++ 把「谁」与「从哪条连接来」彻底分开：身份键是稳定的 `guid`，
   连接键是可变的 `SUserNetInfo(gsid, gcnid)`。
2. **CS 是 netinfo 的唯一权威源**：上线 / 离线 / 顶号都由 CS 按事件改写映射并通知下游，
   SS 不自己猜测重连。
3. **SS 维护两张快表**：`guid → actor`（稳定表）与 `netinfo → actor`（网络快表），
   入站按 netinfo O(1) 命中，出站按当前 netinfo 定向回推到 Gate。
4. 因此战斗内任意定时器 / 推进 / 广播都**不依赖「最近一次入站 Channel」**，
   这是删除 Java 侧 Channel 兜底的前提。

## 关键数据结构

| 结构 | 语义 | 变化时机 |
|---|---|---|
| `guid` | 账号 / 角色的稳定标识，业务与战斗层用它作「谁」 | 不随断线 / 重连改变 |
| `SUserNetInfo` | 网络可变键：`n32GSID`（所在 Gate 实例）+ `n32GCNSID`（Gate 内 GC 会话 id） | 同一用户重连大概率变化 |
| `IsValid()` / `Clear()` | netinfo 的判空与清理能力 | 上线写入、离线清空 |

> C++ 侧记录位置：`CommonCPlus/Include/FBAll_Const.h`。

## CS 侧：事件驱动的权威源

原报告记录位置：`CentralServer/CSBattleMgr/CSUser.cpp`。

| 事件 | 处理 | 下发给 SS |
|---|---|---|
| `OnOnline` | 校验登录合法性（token / 顶号 / 重连标记），用 Gate 上报的 `GSID + GCNSID` 形成新 netinfo 并更新映射 | `OneUserOnline(battleid, userguid, usernetinfo)` |
| `OnOffline` | 清空当前 netinfo | `OneUserOffline(battleid, userguid)`，让 SS 清理反向快表 |
| `KickOutOldUser` / `NetClash` | 同一 `guid` 出现新 `(gsid,gcnid)` 且旧连接仍在：向旧 Gate 踢线 → 旧连接走 Offline 清理 → 新连接走 Online 绑定 | `NotifyUsetNetInfoChange(guid, netinfo)` |

> 关键结论：**重连 / 顶号不是 SS 自己猜的**，而是 CS 作为权威源按事件同步所有下游。
> 上述消息名原报告标注「可能因工程不同而略有差异」，协议契约以
> `common/src/main/proto/CSToSS.proto` 等 proto2 定义为准。

## SS 侧：双快表与路由

原报告记录位置：`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp`、
`SceneServer/SSBattleMgr/SSWorkThreadMgr.*`。

| 快表 | Key | Value | 作用 |
|---|---|---|---|
| `m_User2ActorMapByGuid` | `guid` | Actor / 玩家实体 | 业务逻辑永远按稳定身份找人 |
| `m_User2ActorMapByNetInfo` | `SUserNetInfo(gsid,gcnid)` | 同一个 Actor | 网络入口只拿到 netinfo 时 O(1) 命中 |

- 收到 `OneUserOnline`：更新 `guid` 表，写入 `netinfo` 表；若该 guid 的旧 netinfo
  仍在表内，**先清理旧 key**，避免旧连接继续命中 actor。
- 收到 `OneUserOffline`：从 netinfo 快表移除当前 key；actor 可保留（战斗内掉线等待重连），
  但**网络快表必须清理**。
- 入站（GS→SS）：GS 转发携带 netinfo，SS 用 `m_User2ActorMapByNetInfo` 直接找 actor。
- 出站（SS→GS→GC）：actor 持有当前 netinfo，组装
  `OrderPostToGC(usernetinfo=[(gsid,gcnid)], othermsgid, othermsg)`，
  按 `gsid` 找到对应 Gate 连接，Gate 再用 `gcnid` 精确找到客户端连接。

## 重连与战斗内语义

- 断线时**不立即销毁战斗内用户**：Offline 只清理 netinfo 快表，actor 保留并标记离线，等待重连。
- 重连时**只更新 netinfo**：CS 触发变更通知，SS 把该 guid 的 netinfo 换成新
  `(gsid,gcnid)`，actor 重新标记为在线 / 可控，战斗状态不重建。

## 为什么这样设计

- 若用「最近一次入站 Channel」做回推依据，重连 / 顶号 / 多 Gate 实例下会错投到旧连接，
  且战斗内定时器无法可靠找到目标。
- 把稳定的 `guid` 与可变的 netinfo 分开后，业务层只认身份、网络层只认连接，
  两者由 CS 的事件通知保持一致，SS 无需感知连接生命周期的复杂度。

## Java 迁移提示

- 现行落点见 `CODEBUDDY.md`：`gs/GateServerManager` + `battle/manager/UserNetRegistry`
  （gsid + nsid → guid）承担路由，SS 通过 `GSToSS.AskRegiste` 主动连 Gate 建立回推路由。
- 原报告第 6 节的「Java 落地清单」（把 `BattleUserInfo.userId` 改为 guid、
  维护双向映射、删除 `userToGateChannel`）是**当时的改造目标**，不是现行待办；
  现行实现与缺口以代码和现行 change 为准，SHALL NOT 照搬为 TODO。
- 协议线格式不可混用：客户端↔服务器为小端 4 字节长度帧 +
  `[int32LE msgId][protobuf payload]`，服务器↔服务器为 `ServerMessage(msgId, payload)`。

## 源码定位

原报告记录的 C++ 位置（**无行号，见【待确认】**）：

- `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h`
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUser.cpp`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/`
  （`BattleLogicThreadActor.cpp`、`SSWorkThreadMgr.*`）

## 【待确认】

- 本页 C++ 结构名、表名、函数名与消息名来自 2026 年的一篇代码逻辑梳理报告，
  **未在 `cpp_lastwar/` 源码中逐项复核行号**，且原报告自注「消息名可能因工程不同略有差异」。
  按 `.codebuddy/rules/移植文档沉淀规则.md` 第 5 条，SHALL 后续用
  `search_cpp_server.py --server cs|ss|gs` 考古确认后再升级为确定结论。
- `SUserNetInfo` 在现行 Java 工程中仅 `common/src/main/proto/CSToSS.proto` 有对应定义，
  Java 侧字段语义与 C++ 是否完全等价尚未逐字段对抗验证。

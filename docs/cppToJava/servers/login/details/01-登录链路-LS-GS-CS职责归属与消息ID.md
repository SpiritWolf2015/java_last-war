---
status: current
owner: lastwar-docs
token: ls
updated: 2026-11-27
---

# 登录链路：LS / GS / CS 职责归属与消息 ID

## 背景与范围

本页把 `docs/cppToJava/login/` 三篇早期实施报告
（`CENTRAL_SERVER_LOGIN_ANALYSIS.md`、`登录协议改造移植总结.md`、
`登录流程对比分析.md`）中的**稳定 C++ 语义结论**升级为可复用知识库条目。
原报告按批 2 逐篇评估结论删除，评估真源见
`openspec/changes/reorganize-docs-information-architecture/batch2-assessment.md`。

按 `servers/login/00-索引.md` 的约定，SHALL 在本目录**新建**文档、不改写原报告；
本页只沉淀结论，不复制报告里的过期 Java 现状描述与后续计划。
server token 为 `ls`；其中 CS 侧「用户数据生命周期」部分同时归 `servers/central/`。

## 结论摘要

1. **职责三分**：LS 只做认证、不查 DB；GS 只做透明转发、不做业务逻辑；
   CS 是用户数据生命周期的唯一权威（老用户加载 / 新用户注册）。
2. **登录消息链**：`40961`（Robot→LS）→ `512` / `513`（LS→Robot）→
   `8193`（Robot→GS）→ GS 封装 `GSToCS::ReportGCMsg` → CS 解包按原消息 ID 分发。
3. **CS 侧三段式**：按 `(Username, SDK_ID)` 查内存索引；老用户走
   「内存 → Redis → MySQL」逐级加载，新用户走「生成 GUID → 建对象 → 注册索引 → 落库 → 上线」。
4. **设计原因**：认证与业务解耦，使 LS 可独立替换 SDK、GS 无需感知玩家数据，
   CS 独占注册与持久化，避免多处写用户数据产生不一致。

## 关键类与职责

| 层 | C++ 侧（报告记录名） | 职责 |
|---|---|---|
| LS | `LoginServer` | 校验 Token / SessionID（第三方 SDK），签发凭证；不创建、不查询用户数据 |
| GS | `CGSKernel::OnMsgFromGC` | 基础校验（如 `IsUserCanLogin`），把 GC 业务消息封装转发给 CS |
| CS | `CCSKernel::OnMsgFromGS_ReportGCMsg` | 解包 `ReportGCMsg`，提取原消息体与 `NSID` |
| CS | `CCSUserMgr::UserAskLogin` | 核心逻辑：查用户、加载数据或触发注册、上线 |
| CS | `m_AllUserName2GUIDMap` | `(Username, SDK_ID)` → GUID 的内存索引 |

## 核心函数与调用链

```
Robot --40961 AskLogin(uin, sessionid, platform)--> LS
LS    --512 NotifyLoginResult(UserId | <0)--------> Robot
LS    --513 NotifyServerBSAddr(BS 列表)-----------> Robot
Robot --8193 GCToCS::Login(Platform, Uin, Token, EquipmentID)--> GS
GS    --GSToCS::ReportGCMsg(封装 8193 + NSID)-----> CS
CS    CCSUserMgr::OnMgrFromGC_AskLogin -> UserAskLogin
        ├─ 老用户: GetUserByGuid -> Redis(热数据) -> CSToDB::QueryUserReq(MySQL)
        └─ 新用户: CombineGUID -> new CCSUser -> m_AllUserName2GUIDMap
                   -> InsertNewUserToMysql -> pcUser->OnOnline(...)
CS    --登录成功响应--> GS --UserBaseInfo--> Robot
```

## 算法语义 / 技术细节

- **老用户三段式**：先查内存（刚断线可直接复用对象），未命中查 Redis 热数据，
  仍未命中才发 `CSToDB::QueryUserReq` 给 DB 线程异步加载 MySQL。三级缓存的目的是
  避免登录峰值直接压到 DB。
- **新用户注册**：GUID 由 `CombineGUID()` 全局分配；对象初始化后立即写内存索引与
  MySQL，再触发 `OnOnline` 下发初始数据。顺序是「先注册索引、再落库、再上线」。
- **Gate 封装语义**：GS 不解析 8193 的业务内容，只把它作为 payload 装进
  `ReportGCMsg` 并附带 `NSID`；CS 按解包后的**原消息 ID** 路由，而不是按封装消息 ID。

## 登录协议 ID

| 阶段 | 消息 | ID | 方向 | 载荷 / 语义 |
|---|---|---|---|---|
| LS 认证 | `eMsgToLSFromGC_AskLogin` | 40961 | Robot→LS | `uin` / `sessionid`(Token) / `platform` |
| LS 回包 | `eMsgToGCFromLS_NotifyLoginResult` | 512 | LS→Robot | 成功返回 UserId，失败返回负值 |
| LS 回包 | `eMsgToGCFromLS_NotifyServerBSAddr` | 513 | LS→Robot | 负载均衡服（BS）地址列表 |
| GS 登录 | `GCToCS::Login` | 8193 / `0x2001` | Robot→GS | Platform ID / Uin / Token / Equipment ID |
| GS→CS | `GSToCS::ReportGCMsg` | — | GS→CS | 封装 8193 消息体 + NSID |

现行 Java 侧固定消息 ID 序列见 `CODEBUDDY.md`（LS 40961 → BS 32770 → GS 8193 → …），
协议契约以 `common/src/main/proto/` 下的 proto2 枚举值为准。

## 为什么这样设计

- **身份与认证分离**：LS 只回答「这个凭证合法吗」，不回答「这个玩家是谁、有什么数据」，
  因此 SDK 变更不会波及 CS / GS。
- **单一权威源**：注册与数据加载只在 CS，避免 LS / GS 各自写用户表。
- **Gate 无状态化**：GS 只转发，不持有玩家业务态，便于多实例水平扩展。

## 优点 / 局限 / 坑点

- 优点：三级缓存挡住登录峰值；GS 可无状态扩展；注册逻辑集中。
- 坑点：`NSID` 与业务 `guid` 是两类键，混用会让回推错投到旧连接；
  跨服路由的键语义见 `servers/common/details/01-跨服路由-guid与SUserNetInfo解耦.md`。
- 坑点：老用户「内存复用」要求离线时对象不能直接销毁，与战斗内掉线等待重连的语义配套。

## Java 迁移提示

- 现行落点：`login-server` 负责认证、`gate-server` 负责转发与回推路由、
  `central-server` 负责匹配与持久化，端口与部署形态见 `CODEBUDDY.md`。
- 早期报告里的「AuthService 为 Mock」「Central Server 移植是下一步」是**当时的判断**，
  现行 CS 已完整移植，SHALL NOT 当作现状引用。
- 报告中的「Java 需实现 DAO / Repository」属于历史建议，现行持久化走原生 JDBC，
  配置由 XML 读取，SHALL NOT 照抄 Spring 容器注解。

## 源码定位

原报告记录的 C++ 位置（**无行号，见【待确认】**）：

- `C:/lastWar/Server_2015021/cpp_lastwar/LoginServer/`
- `C:/lastWar/Server_2015021/cpp_lastwar/GateServer/`（`CGSKernel`）
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/`
  （`CCSUserMgr::UserAskLogin`、`CSUser.cpp`）

## 【待确认】

- 本页的 C++ 类名、函数名与消息号来自三篇 2026 年分析报告，
  **未在 `cpp_lastwar/` 源码中逐项复核行号**。按
  `.codebuddy/rules/移植文档沉淀规则.md` 第 5 条，SHALL 后续用
  `search_cpp_server.py --server ls|cs|gs` 考古确认后再升级为确定结论。
- `GSToCS::ReportGCMsg`、`CCSUserMgr::OnMgrFromGC_AskLogin` 等名称可能随工程版本有差异。
- 原报告未覆盖「前置认证阶段（Robot→Login→Balance）」的细节，本页从缺。

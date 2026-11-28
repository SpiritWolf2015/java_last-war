---
status: legacy
owner: lastwar-docs
token: docs
updated: 2026-11-28
---

> 【legacy】本文档为历史原始素材，结论已消化进现行知识库，SHALL NOT 作为设计依据。

# C++ 服务器登录与注册逻辑流程深度分析

基于对 C++ 原版服务器代码（主要是 `LoginServer`, `GateServer` 和 `CentralServer`）的深入代码走查，本文档详细分析了从 Robot 客户端发起登录到 Central Server 处理用户注册/数据加载的完整链路。

## 1. 核心结论

**“注册”与“数据加载”的职责归属：**

*   **Login Server (LS)**: **不负责**用户数据的创建或查询。它仅作为认证网关，验证 Token/SessionID 的合法性（通常通过第三方 SDK）。
*   **Gate Server (GS)**: **不负责**业务逻辑。它作为透明代理，将通过认证的连接和消息转发给后端。
*   **Central Server (CS)**: **核心负责**用户数据的生命周期管理。
    *   **老用户**: 从 Redis 或 MySQL 加载数据。
    *   **新用户**: 在此处触发“注册”逻辑（生成 GUID，创建数据，写入 DB）。

---

## 2. 完整消息链路分析

整个登录流程涉及 4 个节点的交互：`Robot` -> `Gate` -> `Central` (及 `Login` 的前置认证)。

### 阶段一：前置认证 (Robot -> Login -> Balance)
*(此阶段在之前的分析中已覆盖，Robot 获取 Token 和 Gate 地址，此处略过)*

### 阶段二：连接网关 (Robot -> Gate)

1.  **Robot 发送**: `EmsgToGs_AskLogin`
    *   **消息**: `GCToCS::Login` (ID: `8193` / `0x2001`)
    *   **内容**: Platform ID, Username (Uin), Password (Token), Equipment ID。
    *   **目的**: 携带从 LS 获取的凭证，向 Gate 发起连接。

2.  **Gate 处理**: `CGSKernel::OnMsgFromGC`
    *   **验证**: 做基础的 Token 非空检查 (`IsUserCanLogin`)。
    *   **转发**: **关键步骤**。Gate Server 将收到的 `8193` 消息体，封装在内部协议 `GSToCS::ReportGCMsg` (ID: `eMsgToCSFromGS_ReportGCMsg`) 中。
    *   **发送**: 将封装后的消息发送给 **Central Server**。

### 阶段三：核心逻辑处理 (Gate -> Central)

3.  **Central 接收**: `CCSKernel::OnMsgFromGS_ReportGCMsg`
    *   **解包**: 解析 `ReportGCMsg`，提取出原始的 `8193` 消息体和 `NSID` (NetSessionID)。
    *   **分发**: 根据原始消息 ID (`8193`) 路由到 `CCSUserMgr::OnMgrFromGC_AskLogin`。

4.  **Central 处理**: `CCSUserMgr::UserAskLogin` **(核心逻辑所在)**
    在此函数中，CS 根据 `(Username, SDK_ID)` 组合键在内存索引 `m_AllUserName2GUIDMap` 中查找用户。

    #### 分支 A：老用户 (已存在)
    *   **逻辑**:
        1.  **内存查找**: `GetUserByGuid(guid)`。如果用户对象已在内存（例如刚断线），直接复用。
        2.  **缓存查找**: `GetUserDBCacheRedisHandler`。尝试从 Redis 读取玩家热数据。
        3.  **数据库查找**: 如果 Redis 未命中，发送 `CSToDB::QueryUserReq` 消息给 DB 线程，异步从 MySQL 加载。

    #### 分支 B：新用户 (不存在) -> **触发注册流程**
    *   **逻辑**:
        1.  **生成 GUID**: `CombineGUID()` 分配全局唯一 ID。
        2.  **创建对象**: `new CCSUser`，初始化默认数据（注册时间、平台等）。
        3.  **内存注册**: 将新用户加入全局索引表 `m_AllUserName2GUIDMap`。
        4.  **持久化**: 调用 `InsertNewUserToMysql` 将新用户记录插入数据库。
        5.  **上线**: 调用 `pcUser->OnOnline(...)` 触发上线事件（如发送初始数据给客户端）。

---

## 3. 流程图解

```mermaid
sequenceDiagram
    participant Robot as Robot Client
    participant Gate as Gate Server
    participant CS as Central Server
    participant DB as Database/Redis

    Note over Robot, Gate: 阶段二：连接网关
    Robot->>Gate: GCToCS::Login (8193)\n[Name, Token, Platform]
    
    Note over Gate, CS: 阶段三：逻辑处理
    Gate->>Gate: Basic Validation
    Gate->>CS: GSToCS::ReportGCMsg (Wrapper)\n[Contains 8193 Msg]
    
    CS->>CS: CCSUserMgr::UserAskLogin
    
    alt User Exists (Old User)
        CS->>DB: Query User Data (Redis/MySQL)
        DB-->>CS: Return User Data
    else User Not Exists (New User)
        CS->>CS: Generate New GUID
        CS->>CS: Create CCSUser Object
        CS->>DB: InsertNewUserToMysql (Registration)
        CS->>CS: Add to Memory Map
    end
    
    CS->>Gate: Login Success Response
    Gate->>Robot: UserBaseInfo (Login Success)
```

## 4. 对 Java 移植的指导意义

1.  **Login Server**: 保持现状。目前的 Mock 实现（仅验证 Token，不查 DB）是符合架构设计的正确做法。
2.  **Gate Server**: 重点实现**消息转发机制**。Java 版 Gate Server 需要能够识别特定的业务消息（如 Login），并将其透传给 Central Server，而不是尝试自己处理业务。
3.  **Central Server**: **移植工作的下一个重心**。
    *   需要实现 DB 访问层 (DAO/Repository)。
    *   需要复刻 `UserAskLogin` 中的“查找-加载-创建”三段式逻辑。
    *   这是游戏数据持久化和玩家生命周期管理的起点。

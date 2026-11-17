# server-to-server-heartbeat Specification

## Purpose
TBD - created by archiving change align-server-to-server-heartbeat-with-cpp. Update Purpose after archive.
## Requirements
### Requirement: 服务器间心跳 SHALL 只有 C++ 的三条链路，且按方向注册 handler

服务器间心跳 SHALL 只存在三条链路。下表是 **Java 侧**的消息与回包契约；
其中 GateServer → SceneServer 的回包在 C++ 参考实现中不存在，属刻意差异（见下注）：

| 方向 | 请求 | 回包 |
|---|---|---|
| GateServer → CentralServer | `GSToCS.Asking` 8193 | `CSToGS.AskPing` 24577 |
| GateServer → SceneServer | `GSToSS.AskPing` 16385 | `SSToGS.AskPingRet` 24577（Java 侧应答；C++ 参考实现无应答） |
| SceneServer → CentralServer | `SSToCS.AskPing` 8193 | `CSToSS.PingRet` 16385 |

注：C++ 参考实现里这条链路是单向的——Gate 发出 16385 后，Scene 侧未注册该消息、
兜底分发只转发 16387，请求被静默丢弃；24577 的回包消息与处理函数在 C++ 里只有定义、
没有生产构造点。Java 侧的 24577 应答用于自身的连接健康判定，
SHALL 被记录为刻意差异，而非「与 C++ 一致」。

LoginServer 与 BalanceServer SHALL NOT 参与服务器间心跳（既不发送也不注册 handler）。
心跳消息 SHALL 按 (发送方 namespace, msgId) 分方向注册 handler；
8193 / 16385 / 24577 三个数值均被多个命名空间共用，SHALL NOT 依赖 msgId 单值判断来源。

#### Scenario: Gate 只给 central 与 scene 发心跳
- **WHEN** `ServerConnectionManager` 的心跳周期到达
- **THEN** SHALL 只向 CENTRAL_SERVER（8193）与 SCENE_SERVER（16385）发送
- **AND** SHALL NOT 向 LOGIN_SERVER / BALANCE_SERVER 发送任何心跳

#### Scenario: 登录/余额服务器不再报 8193 无 handler
- **WHEN** all-in-one 运行一个心跳周期
- **THEN** 日志 SHALL NOT 出现 `No handler found for message: Unknown (ID: 8193) ... for server: LoginServer`
      或 `... for server: BalanceServer`

#### Scenario: 同值不同义的心跳请求共存于 CentralServer
- **WHEN** CentralServer 收到 GS 发来的 8193（peer=GS）与 SS 发来的 8193（peer=SS）
- **THEN** SHALL 分别路由到 GS 与 SS 两个 handler，前者回 `CSToGS.AskPing`(24577)，后者回 `CSToSS.PingRet`(16385)
- **AND** 两者 SHALL NOT 互相覆盖

#### Scenario: 回包按来源解析
- **WHEN** Gate 收到 24577 的回包
- **THEN** 来自 CS 的 SHALL 按 `CSToGS.AskPing` 解析，来自 SS 的 SHALL 按 `SSToGS.AskPingRet` 解析

#### Scenario: Scene 补齐到 Central 的心跳
- **WHEN** SceneServer 的心跳周期到达
- **THEN** SHALL 向 CentralServer 发送 `SSToCS.AskPing`(8193)
- **AND** 收到 `CSToSS.PingRet`(16385) 后 SHALL 只记录往返耗时，SHALL NOT 影响战斗主循环

### Requirement: SS 到 CS 的心跳 SHALL 刷新该 SceneServer 实例的新鲜时间

中心服每次收到某个 SceneServer 实例发来的 8193 ping 请求时，SHALL 记下该实例的一次新鲜到达：

- 记录的时间 SHALL 是中心服收到请求时的本地当前时间，SHALL NOT 是请求里携带的 time 字段。
- 刷新 SHALL 只作用于发送该请求的那个 SceneServer 实例，SHALL NOT 影响其它实例。
- 8193 同时是 GateServer 发往中心服的心跳请求；Gate 发来的 8193 SHALL NOT 触发任何
  SceneServer 实例的新鲜刷新（按发送方区分，不按 msgId 单值判断）。
- 实例完成登记时 SHALL 立即被视为新鲜，SHALL NOT 等到第一次 ping 到达才可被选中。

#### Scenario: 1.1 收到 SS ping 刷新新鲜时间
- **WHEN** 中心服收到某 SceneServer 实例的 8193 ping 请求并正常回包
- **THEN** 该实例记录的新鲜时间 SHALL 更新为收到请求时的中心服本地时间
- **AND** 回包仍 SHALL 是 `CSToSS.PingRet`(16385)，消息类型与 msgId SHALL NOT 改变

#### Scenario: 1.2 同值的 GS ping 不刷新 SS 新鲜时间
- **WHEN** 中心服收到 GateServer 发来的 8193 请求
- **THEN** 任何 SceneServer 实例的新鲜时间 SHALL NOT 被改变
- **AND** 回包仍 SHALL 是 `CSToGS.AskPing`(24577)

#### Scenario: 1.3 登记即视为新鲜
- **WHEN** 一个 SceneServer 实例完成登记且尚未发出第一次 ping
- **THEN** 该实例 SHALL 满足新鲜条件、可被选路选中

### Requirement: 为战斗选择 SceneServer 实例 SHALL 跳过超过新鲜阈值的实例

- 新鲜阈值 SHALL 是心跳周期的两倍。当前心跳周期为 30 秒，故阈值 SHALL 为 60 秒；
  心跳周期调整时阈值 SHALL 随之按两倍关系调整。
- 超过阈值未收到 ping 的实例 SHALL NOT 被选中，即使其连接仍报告为活跃。
- 全部实例都不新鲜时 SHALL 返回「无可用实例」（不建战并以明确失败处理），
  SHALL NOT 退回到任意一台实例、也 SHALL NOT 退回队首。
- 本判据 SHALL 只作用于「选择实例」这一步；对已经选定的实例取连接时，
  SHALL NOT 因新鲜度再次拒绝（仍只按连接可用性判定）。

#### Scenario: 2.1 假死实例被跳过，新鲜实例被选中
- **WHEN** 两台 SceneServer 实例均已登记，其中一台超过阈值未 ping、另一台在阈值内 ping 过
- **THEN** 选路 SHALL 只选中后者
- **AND** 两台的连接都仍报告为活跃时，结果 SHALL 不变

#### Scenario: 2.2 全部不新鲜时返回无可用实例
- **WHEN** 所有已登记 SceneServer 实例都超过阈值未 ping
- **THEN** 选路 SHALL 返回无可用实例
- **AND** SHALL NOT 返回任意一台实例的 ID

#### Scenario: 2.3 阈值是心跳周期的两倍而非固定 20 秒
- **WHEN** 心跳周期为 30 秒
- **THEN** 新鲜阈值 SHALL 为 60 秒
- **AND** 一台在 20 秒前 ping 过、但仍在 60 秒内的实例 SHALL 被视为新鲜

#### Scenario: 2.4 判据只作用于选路
- **WHEN** 已选定某实例并按该实例 ID 取连接
- **THEN** 取连接 SHALL 只按连接可用性判定
- **AND** 该实例即便超过阈值未 ping，只要连接可用，取连接 SHALL 仍返回该连接

### Requirement: 服务器间心跳回包的 time 字段 SHALL 回显请求里的 time

服务器间心跳的回包 time 字段 SHALL 原样带回对应请求里的 time，
SHALL NOT 使用应答方的本地当前时间。
请求里未携带 time 时 SHALL 回 0（沿用既有的尽力解析契约），SHALL NOT 回退到本地当前时间。
该字段的用途是让接收方按 `当前时间 - 回包 time` 计算完整往返耗时。

#### Scenario: 3.1 三条链路的入站 handler 应答回显请求 time
- **WHEN** 中心服收到 GS 发来的 8193 或 SS 发来的 8193，且请求携带 time
- **THEN** 对应回包（`CSToGS.AskPing` 24577 / `CSToSS.PingRet` 16385）的 time SHALL 与请求 time 相等
- **AND** 场景服收到 GS 发来的 16385 时，`SSToGS.AskPingRet` 24577 的 time SHALL 同样与请求 time 相等
- **AND** 回包的消息类型与 msgId SHALL NOT 改变

#### Scenario: 3.2 兜底 8193 应答路径回显请求 time
- **WHEN** 服务器间连接管理器在兜底路径直接应答一个携带 time 的 8193 请求
- **THEN** 回包 `CSToGS.AskPing` 的 time SHALL 与请求 time 相等
- **AND** SHALL NOT 使用应答方的本地当前时间

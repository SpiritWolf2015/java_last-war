## ADDED Requirements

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

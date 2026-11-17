## ADDED Requirements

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

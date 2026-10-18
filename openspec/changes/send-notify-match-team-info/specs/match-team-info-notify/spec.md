## ADDED Requirements

### Requirement: 创建匹配队伍成功后 SHALL 下发队伍信息
CentralServer 处理 `AskCreateMatchTeam`(8280) 成功后 SHALL 向发起玩家下发 `NotifyMatchTeamBaseInfo`(222)，随后下发 `NotifyMatchTeamPlayerInfo`(223)。

#### Scenario: 单人创建队伍收到 222 与 223
- **WHEN** 玩家 nsid=N 发送 AskCreateMatchTeam(8280) 且 CentralServer 创建成功
- **THEN** SHALL 向 N 下发 222 与 223 各一条，且 SHALL NOT 下发 msgId=5 (`GSToGC.AskRet`)

#### Scenario: 222 字段对齐 C++ AddOneUser
- **WHEN** 下发 NotifyMatchTeamBaseInfo(222)
- **THEN** `teamid` SHALL 为本次创建的队伍 id，`matchtype` 与 `mapid` SHALL 与请求中的取值一致

#### Scenario: 223 字段对齐 C++ AddOneUser
- **WHEN** 下发 NotifyMatchTeamPlayerInfo(223)
- **THEN** `postion` SHALL 为 0（单人创建），`nickname` / `headid` / `userlevel` SHALL 取自玩家数据（null 时兜底），`isinsert` SHALL 为 true

### Requirement: 成功路径 SHALL NOT 下发 AskRet
`GSToGC.AskRet`(5) SHALL 仅用于表达失败。创建队伍成功时 SHALL NOT 下发该消息（对齐 C++ `OnMsgFromGC_AskCreateMatchTeam` 成功时 `return eNormal`）。

#### Scenario: 创建成功不下发 AskRet
- **WHEN** AskCreateMatchTeam(8280) 创建成功
- **THEN** SHALL NOT 向该玩家下发 msgId=5

#### Scenario: nsid 无绑定 userId 时下发 AskRet
- **WHEN** 该 nsid 没有绑定的 userId
- **THEN** SHALL 下发 AskRet，`askid=8280`、`errorcode=3`

#### Scenario: 绑定 userId 对应用户不存在时下发 AskRet
- **WHEN** 绑定的 userId 在用户表中查不到
- **THEN** SHALL 下发 AskRet，`askid=8280`、`errorcode=4`

### Requirement: 下发 SHALL 复用 OrderPostToGC 通道
222 / 223 SHALL 通过 `CSToGS.OrderPostToGC`(24581) 携带目标 nsid 与 `othermsgid` 发往 GateServer，由 GateServer 转发给客户端。

#### Scenario: 经 Gate 转发到客户端
- **WHEN** CentralServer 下发 222 或 223
- **THEN** SHALL 构造 `CSToGS.OrderPostToGC` 且 `usernetinfo.gcnid=nsid`、`othermsgid=222` 或 `223`，并以 msgId 24581 发往 GateServer 通道

#### Scenario: Gate 侧可见转发记录
- **WHEN** 客户端创建队伍成功
- **THEN** gate-server 日志 SHALL 出现 `Forwarded message 222 to client` 与 `Forwarded message 223 to client`

### Requirement: teamId SHALL 独立于 userId 生成
`NotifyMatchTeamBaseInfo.teamid` 是 uint32，SHALL 由独立自增序列生成，SHALL NOT 直接复用可能为 `Long` 的 userId。

#### Scenario: 多次创建得到不同 teamId
- **WHEN** 同一玩家解散队伍后再次创建
- **THEN** 新队伍的 teamid SHALL 与上一次不同

## Why

`SceneServerAnalysis` 的 `details/02-...选路与归属绑定.md` §13.4 与
`08-Java迁移代码对照表.md` §26.4 登记了 4 处「回包 time 取应答时刻系统时间」的待改清单
（由 change `align-cpp-heartbeat-ack-and-pong-time-facts` 全库实证确证）。
本轮按该清单修正，使 Java 服务器间心跳回包重新对齐 C++ 的字段语义。

C++ 原件中，`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155`（SS→CS）与 `:252`（GS→CS）
等四处应答都 `set_time(请求里的 time)`；接收方
`GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:48-50`、
`GSKernel_MainThread_SSMsgHandler.cpp:60-63`、
`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53` 用 `now - pong.time()` 计算完整往返耗时。
也就是说 `time` 的语义是「请求发起时刻」，必须原样回显。

Java 侧请求构造是正确的（`common/.../ServerConnectionManager.java:752-772` 三分支 `.setTime(now)`），
但 4 处应答都取 `System.currentTimeMillis()`；三个 handler 里 `HeartbeatTime.extract(...)` 已把请求
time 取出，却只喂了 `LOGGER.debug`。当前 Java 接收侧也只把 time 用于 debug 日志、不算 RTT，
所以偏差静默无害；但字段语义已错，且将来补 RTT 监控时按 C++ 公式只会得到「应答→接收」单向延迟（≈0）。

## What Changes

- 4 处应答的 `time` 改为回显请求 time：
  - `central-server/.../GsToCsHeartbeatHandler.java` 与 `SsToCsHeartbeatHandler.java`
  - `scene-server/.../GsToSsHeartbeatHandler.java`
  - `common/.../connection/ServerConnectionManager.java` 的兜底 8193 应答路径
- 补 4 个语义锁定测试，断言「回包 time == 请求 time」，并做真红验证。
- 按 `移植文档沉淀规则.md` 派 `doc-syncer` 把 §13.4 / §26.4 的【待改文件清单】
  追加「已修正」结论（只增不覆盖），`details/00` 索引登记。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `server-to-server-heartbeat`：ADDED 一条 Requirement「回包 time 字段 SHALL 回显请求里的 time」，
  含 2 个 Scenario；既有 3 条 Requirement 与 12 个 Scenario 不变。

## Impact

- **A6（完整复刻 C++ 语义 + 文档回写）**：本轮把此前登记的偏差真正补齐；
  只复刻 C++ 有调用点的字段语义，不照抄 RTT 计算（Java 接收侧仍不算 RTT，见 Non-Goals）。
- **A8（线格式不变）**：只改 protobuf 字段取值，消息类型、msgId、两种线格式、`NetUtils.sendMsg`
  调用方式一律不变。
- **A9（外部源码只读）**：`cpp_lastwar` 仅只读引用，引用一律用绝对路径。
- **A5（路由唯一归属）**：不触及，`(peer, msgId)` 分表不变。

**刻意偏离（按 config.yaml 要求在 Impact 显式声明）**：不补 RTT 计算。C++ 接收方会算
`now - pong.time()`，Java 接收侧 `handleHeartbeatResponse` 仍只把 time 用于 debug 日志、
健康判定只看 `connectionStatus.set(true)`。本 change 只恢复字段语义（为将来补 RTT 铺路），
不新增 Java 侧原本没有的 RTT 监控，避免扩大范围；理由写在 `design.md` 决策 5。

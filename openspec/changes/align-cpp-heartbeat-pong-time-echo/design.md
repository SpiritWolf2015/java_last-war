## Context

### C++ 语义（只读原件，路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 环节 | 位置 | 事实 |
|---|---|---|
| 请求 time | `GateServer/GSKernel/GSKernel_MainThread.cpp:131,149,158` 等 | `set_time(GetMiliSecond())`，即请求发起时刻 |
| SS→CS 应答 | `CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:146-159`，`:155` | `sPingRet.set_time(spAskPing->time())` —— **回显请求 time** |
| GS→CS 应答 | 同文件 `:243-257`，`:252` | `sMsg.set_time(sAskPing->time())` —— **回显请求 time** |
| 客户端 ping 应答 | `SceneServer/SSBattleMgr/SSUser.cpp:53`、`GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:111` | 同样回显请求 time |
| 接收方 | `GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:48-50`、`GSKernel_MainThread_SSMsgHandler.cpp:60-63`、`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53` | `tTickSpan = now - pong.time()` 算完整 RTT |

即 `time` 是「请求发起时刻」的回显字段，不是「应答时刻」。

### Java 现状（本轮实测）

- 请求构造正确：`common/.../connection/ServerConnectionManager.java:752-772` 三个分支 `.setTime(now)`。
- **4 处应答取 `System.currentTimeMillis()`**（`grep -rn "setTime(System.currentTimeMillis())"` 实测）：
  1. `central-server/.../handler/GsToCsHeartbeatHandler.java:44`
  2. `central-server/.../handler/SsToCsHeartbeatHandler.java:50`
  3. `scene-server/.../handler/GsToSsHeartbeatHandler.java:44`
  4. `common/.../connection/ServerConnectionManager.java:820`（`handleHeartbeatRequest` 兜底 8193 应答）
- 三个 handler 里 `HeartbeatTime.extract(message, <请求默认实例>)` 已把请求 time 取出并赋给
  `remoteTime`，但只用于 `LOGGER.debug("... remoteTime={}")`，回包另取系统时间——等于取了不用。
- 接收侧 `ServerConnectionManager.java:790-813` 把回包 time 存进 `remoteTime`，**也只用于 debug 日志**；
  健康判定只看 `connectionStatus.set(true)`（`:805-808`），**不计算 RTT**。
  ⇒ 当前无功能影响，但 debug 日志 `time=` 语义已错，且将来补 RTT 会踩坑。
- 同仓库正确对照：`gate-server/.../handler/AskPingSSHandler.java:58` `.setTime(askPingSS.getTime())`，
  `AskPingSSHandlerTest#assertPingRetFrame` 断言「time 必须回显请求中的 time」。
- **全库另有第 5 处** `central-server/.../handler/SsAskRegisteHandler.java:68`
  `.setTime(System.currentTimeMillis())`，那是 `CSToSS.AskRegisteRet` 注册应答的 `curtime`，
  **不是心跳回包、不在 §13.4 / §26.4 清单内，SHALL NOT 改动**。

## Goals / Non-Goals

**Goals：**

- 4 处心跳回包 `time` 改为回显请求 time，恢复与 C++ 一致的字段语义。
- 补 4 个语义锁定测试（每条链路 1 个），并做真红验证。
- 按规则回写 `SceneServerAnalysis`，把 §13.4 / §26.4 的【待改文件清单】升级为「已修正」。

**Non-Goals：**

- 不新增 Java 侧 RTT 计算 / 超时判定（接收侧行为不变）。
- 不改 GS→SS 应答链路本身（已登记为刻意差异，见 change
  `align-cpp-heartbeat-ack-and-pong-time-facts`）。
- 不改心跳周期（30s）、msgId、消息类型、线格式、`NetUtils.sendMsg` 调用方式。
- 不改 `SsAskRegisteHandler.java:68`（注册应答 curtime）。
- 不动 `BattleSession`，不新增类、`getInstance()`、容器反查、裸虚拟线程。

## Decisions

**决策 1：三个 handler 用现成的 `remoteTime`。**
`HeartbeatTime.extract(...)` 已把请求 time 取出，直接把 `.setTime(System.currentTimeMillis())`
改为 `.setTime(remoteTime)` 即可，不新增变量、不改解析逻辑。
`HeartbeatTime` 的契约是「尽力按 (byte[] | 目标类型 | 其它同构类型) 三种入站形态取 time，
取不到回退 0」（`common/.../heartbeat/HeartbeatTime.java:20-38`）；异常入站形态下回包 time 变为 0，
与 C++ `ParseProtoMsg` 失败即不回包相比更宽松，但属既有设计，本 change 不改。

**决策 2：第 4 处回显 `ping.getTime()`，不用 `remoteTime`。**
`ServerConnectionManager.handleHeartbeatRequest`（`:815-830`）是 private 兜底路径，
解析出的是 `GSToCS.Asking ping`，没有 `remoteTime` 变量。
§13.4 / §26.4 清单第 4 格写「应改为 `.setTime(remoteTime)`」不准确，实施时改为
`.setTime(ping.hasTime() ? ping.getTime() : 0L)`，并把日志里已有的同款三元表达式提取为局部变量复用。
文档同步时 SHALL 追加订正说明（只增不覆盖）。

**决策 3：测试落在既有测试类，不新建文件。**
- `CentralHeartbeatHandlersTest`（central-server）加 2 个用例（GS→CS、SS→CS）；
- `SceneHeartbeatHandlersTest`（scene-server）加 1 个用例（GS→SS）；
- `ServerHeartbeatHandlersTest`（common）加 1 个用例（反射调 private `handleHeartbeatRequest`）。
三个 handler 用 `EmbeddedChannel` 捕获 `NetUtils.sendMsg` 写出的 ByteBuf
（格式 `[int32LE msgId][protobuf payload]`），解析回包后断言 `getTime()`；
兜底路径用 Mockito mock `ChannelHandlerContext` 捕获 `writeAndFlush` 的
`ServerMessage`，取 `getData()` 解析。参考 `AskPingSSHandlerTest#assertPingRetFrame` 的既有写法。

**决策 4：spec delta 用 ADDED Requirements。**
新增「回包 time 字段 SHALL 回显请求里的 time」一条 Requirement，含 2 个 Scenario
（3.1 三条链路的 handler 应答、3.2 common 兜底 8193 应答）；
映射到 `tasks.md` 的 4 个命名测试。既有 3 条 Requirement / 12 个 Scenario 不变。

**决策 5：不补 RTT 计算。**
C++ 接收方算 RTT，Java 不算；这是既有刻意差异（Java 用 `connectionStatus` / `ConnectionFsm`
判定健康）。本 change 只恢复字段语义，为将来补 RTT 铺路；若顺手加 RTT 会引入 C++ 之外的新行为，
且需要额外的监控/告警设计，超出本轮范围。

**决策 6：本次不新增 layer contract 声明。**
与同目录存量 handler 形态一致（只 `implements SimpleMessageHandler`），
避免把「存量未覆盖」变成「本 change 引入的契约义务」。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 / 如何满足 |
|---|---|---|
| 1 | SRP 单一职责 | 触及且满足。每个 handler 仍只做「收 ping → 组回包 → 发送」；`SsToCsHeartbeatHandler` 附加的 `touchPing` 不作改动 |
| 2 | OCP 开闭 | 触及且满足。只改字段取值，未改任何方法签名、`MessageHandlerRegistry` 分组机制或框架接口 |
| 3 | LSP 里氏替换 | 不触及。无继承体系变化 |
| 4 | DIP 依赖倒置 | 不触及。无依赖变化 |
| 5 | ISP 接口隔离 | 不触及。无接口变化 |
| 6 | LoD 迪米特 | 触及且满足。handler 只用自身解析出的 `remoteTime`，未穿透到其它对象取时间 |
| 7 | CARP 组合复用 | 不触及 |
| 8 | A1 `BattleSession` 边界 | 不触及。不改 `BattleSession` |
| 9 | A2 业务单例由图持有 | 不触及。无新增单例 / `getInstance()` / 容器反查 |
| 10 | A3 虚拟线程走 `VirtualExecutors` | 不触及。无新建线程或调度器 |
| 11 | A4 Nacos 无本地兜底 | 不触及 |
| 12 | A5 路由唯一归属 | 不触及。`(peer, msgId)` 分表不变，8193 两来源仍互不覆盖 |
| 13 | A6 完整复刻 C++ 语义 + 文档回写 | **触及**。按 C++ `set_time(请求 time)` 复刻字段语义；不照抄无调用点的 RTT 计算（决策 5）；收尾按 `移植文档沉淀规则.md` 派 `doc-syncer` 回写 `SceneServerAnalysis` |
| 14 | A7 实体 GUID | 不触及 |
| 15 | A8 协议/线格式 | **触及且遵守**。只改 protobuf 字段取值；消息类型、msgId、`[int32LE msgId][payload]` 帧、`ServerMessage` 包装均不变 |
| 16 | A9 外部源码只读 | **触及且遵守**。`cpp_lastwar` 仅只读 Read / Grep，引用用绝对路径，未写入 |

## Risks / Trade-offs

- **debug 日志值变化**：`handleHeartbeatResponse` 的 `time=` 从「应答时刻」变为「请求发起时刻」。
  这是预期修正；若有外部按该日志做告警，需知悉（当前无 RTT 计算依赖它）。
- **`HeartbeatTime.extract` 取不到 time 时回 0**：异常入站形态下回包 time 为 0，
  而非此前的一个有效时间戳。属既有 `HeartbeatTime` 契约（尽力解析、失败回 0），
  且 C++ 在解析失败时干脆不回包，本 change 不收紧该边界。
- **`SsAskRegisteHandler.java:68` 易被误改**：同为 `setTime(System.currentTimeMillis())`，
  但属注册应答 curtime。已在 design 决策 2/清单中显式排除，tasks 要求实施前 grep 复核。
- **真红验证需要临时改 4 处**：用脚本备份 → 替换 → 跑定向测试 → `try/finally` 恢复，
  并在 tasks 记录每次 FAIL 的用例名与退出码。

## Migration / Rollback

无数据迁移、无配置变更、无线格式变更。回滚即把 4 处改回 `System.currentTimeMillis()`，
协议仍兼容；但会重新出现「time 语义错误、补 RTT 会踩坑」的状态。

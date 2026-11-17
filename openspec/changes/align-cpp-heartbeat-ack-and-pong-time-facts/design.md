## Context

### 核对 1：C++ GS→SS 心跳是单向发送、无应答

证据链（路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，全部只读）：

| 环节 | 实测位置 | 事实 |
|---|---|---|
| Gate 发 ping | `GateServer/GSKernel/GSKernel_MainThread.cpp:142-167` `CheckSSConnect()` | 每 160s（`CommonCPlus/Include/FBAll_Const.h:39` `c_tDefaultPingCDTick = 1000*160`）发 `GSToSS::AskPing`(16385)，并更新 `pSSInfo->m_tPingTickCounter` |
| Scene 分发表 | `SceneServer/SSBattleMgr/Net/GateSession.cpp:10-15` | `IMsgHandle(GSToSS::eMsgToSSFromGS_Begin=16384, End-Begin)`，**只注册 `eMsgToSSFromGS_AskRegiste`(16386)**，`SetUnKnownMsgHandle(Msg_Handle_Dispath)` |
| Scene 兜底分发 | 同文件 `:65-77` | 剥 8 字节头后**仅当 `n32MsgID == eMsgToSSFromGS_ReportGCMsg`(16387) 才转发**；16385 直接 `return true` 吞掉，**无任何回包构造** |
| 应答消息 | `ThirdFunc/ProtoFile/SSToGS.proto:6,12` | `eMsgToGSFromSS_AskPingRet = 24577`、`message AskPingRet` 只定义了结构 |
| 应答构造点 | 全库 grep | **0 处**。`SSToGS::AskPingRet` 只在 `GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:54` 被解析、`GSKernel.cpp:105-106` 注册 handler、生成产物中出现 |
| Gate 收尾 | `GSKernel_MainThread_SSMsgHandler.cpp:47-66` | 只算 `tTickSpan = GetMiliSecond() - pPingRet.time()` 打日志，**不调 `ResetPing()`** |
| `ResetPing()` | 全库 grep | 只在 `CentralServer/CSBattleMgr/CSSSInfo.cpp:58`（SS→CS 链路）；**GateServer 侧零调用**，`GSKernel.h:164 ResetHeartBeatChange` 仅剩声明 |
| Gate 状态 | `GateServer/GSKernel/GSKernel_MainThread.cpp:155,161`、`Net/M2CSession.cpp:109`、`Net/M2SSession.cpp:56` | `m_tPingTickCounter` 只用于发送节流与连接建立时清零，**从不因收到 pong 而重置** |
| 运行实证 | `Document/knowledge-base/27-SS连接链路深潜.md:119` | 2026-10-07 实测日志 `SILENT_DROP msgid=16385` |

枚举取值：`ThirdFunc/ProtoFile/GSToSS.proto:5-10` `Begin=16384 / AskPing=16385 / AskRegiste=16386 / ReportGCMsg=16387 / End=17000`。

**结论**：C++ 的 GS→SS 心跳是「Gate 单向发、Scene 静默丢弃」；24577 的 handler 与消息定义是未接线的预留协议。
归档 change `2026-10-25-align-server-to-server-heartbeat-with-cpp/design.md:10-12,50,79` 与 `proposal.md`
写的「Scene 回 `SSToGS::AskPingRet`(24577)；Gate 收尾并 `ResetPing()`」**是错误考古结论**。

**Java 侧对照**：`scene-server/.../handler/GsToSsHeartbeatHandler.java` 回 24577，
`common/.../connection/ServerConnectionManager.java:798-808` 解析后 `connectionStatus.set(true)`。
这条成对链路是为 Java 自有的 `connectionStatus` / `ConnectionFsm` 健康判定而造，
C++ 没有对应实现，也不是对齐 C++ 的结果；应登记为**刻意差异**（与归档 change 原有 Non-Goals
「不引入 C++ 没有的心跳超时剔除策略」一致）。

### 核对 2：回包 time 语义偏差真实存在，当前静默无害

| | C++ | Java |
|---|---|---|
| 请求 time | `set_time(GetMiliSecond())`（发起时刻） | 正确：`common/.../ServerConnectionManager.java:752-772` 三个分支 `.setTime(now)` |
| 应答 time | **回显请求 time**：`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155`（SS→CS）、`:252`（GS→CS）、`SceneServer/SSBattleMgr/SSUser.cpp:53`、`GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:111` | **4 处全用 `System.currentTimeMillis()`**：`central-server/.../GsToCsHeartbeatHandler.java:44`、`SsToCsHeartbeatHandler.java:50`、`scene-server/.../GsToSsHeartbeatHandler.java:44`、`common/.../ServerConnectionManager.java:820` |
| 接收方用途 | `now - pong.time()` 算完整 RTT：`GSKernel_MainThread_CSMsgHandler.cpp:48-50`、`GSKernel_MainThread_SSMsgHandler.cpp:60-63`、`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53` | `handleHeartbeatResponse`（`ServerConnectionManager.java:790-813`）把 time 存进 `remoteTime`，**只用于 debug 日志**；健康判定只看 `connectionStatus.set(true)`（`:805-808`），**不计算 RTT** |
| 同仓库对照 | — | **客户端 ping 是对的**：`gate-server/.../AskPingSSHandler.java:58` `.setTime(askPingSS.getTime())` 回显，`AskPingSSHandlerTest` 断言「time 必须回显请求中的 time」 |

关键细节：三个 Java handler 里 `HeartbeatTime.extract(...)` 已经取出请求 time，
但只喂给 `LOGGER.debug("... remoteTime={}")`，回包另取系统时间——等于取了不用。

**影响评估**：当前**无功能影响**（Java 没有 RTT 计算，偏差被两侧「都只打日志」掩盖）；
但 debug 日志里的 `time=` 语义已错（打印服务端当前时间而非发起时刻），
且将来若补 RTT 监控/超时判定，按 C++ 公式 `now - pong.time` 只会得到「应答→接收」单向延迟（≈0），而非 RTT。
修复面很小（4 处改成 `.setTime(remoteTime)`，其中 3 处变量现成），但**本 change 按用户裁定不修**。

## Goals / Non-Goals

**Goals：**

- 把两点从【待确认】升级为确定结论，登记完整证据链。
- 订正主 spec 的 C++ 一致性断言；在 `SceneServerAnalysis` 追加更正小节（只增不覆盖）。
- 把 Java 的 GS→SS 应答与回包 time 偏差显式登记为刻意差异，避免后续被误当成「已对齐」。

**Non-Goals：**

- 不改任何 Java 代码（用户裁定）。
- 不改写已归档 change 的 `design.md` / `proposal.md`（历史记录保留原貌）。
- 不动 `08-Java迁移代码对照表.md` §25.1 表格的既有行：该表格**没有** GS→SS 应答条目，
  只有「三个 handler 模块归属」一行标了 ✅ 已对齐（该结论仍成立）；
  上一轮口头报告说「§25.1 把 GS→SS 标为已对齐」不准确，本轮一并澄清。
- 不新增测试、不跑 `mvn test`（无代码改动，理由见 `tasks.md`）。
- 不动 `BattleSession`，不新增类，不引入 `getInstance()` / 容器反查 / 裸虚拟线程。

## Decisions

**决策 1：只登记、不改代码。** 用户在本轮 AskUserQuestion 中明确选择「另开 change 登记更正」，
排除了「修回包 time 回显」与「调整 GS→SS 应答」。故 `GsToSsHeartbeatHandler` 等 4 处保持现状，
只在文档中把偏差与风险显式化，便于后续单独 change 处理。

**决策 2：不改写归档 change 文件。** 归档目录是带日期的历史记录，改写会破坏可追溯性。
本 change 的 `design.md` / `proposal.md` 明确列出错误位置与正确结论，
并由 `SceneServerAnalysis` 的追加小节声明「以本轮实测为准」，形成交叉引用。

**决策 3：【待确认】的升级方式遵守「只增不覆盖」。** `details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md`
§12.6 与 `08-Java迁移代码对照表.md` §25.2 的【待确认】段落**原文保留、不删、不改写**，
在各文档末尾追加「后续核对结论」小节，逐条标注「第 1 点 / 第 2 点已确证」，
给出确定结论、证据行号与 Java 侧影响评估；`details/00-索引与写作约定.md` 按 02 模块章节登记。
`01-C++消息与线程模型.md` §8 的【待确认】引用同样以追加方式指向新小节。

**决策 4：主 spec 走 spec delta 订正。** `openspec/specs/server-to-server-heartbeat/spec.md:8`
「消息与回包 SHALL 与 C++ 一致」与 `:13` GS→SS 回包行是错误断言，
用 `## MODIFIED Requirements` 更正 Requirement 1 的这两处，
**保留全部 5 个既有 Scenario**（Java 可观察行为未变）。归档时按 openspec 流程同步主 spec。

**决策 5：验收以文档一致性为准。** 无代码改动，故不新增语义锁定测试、不重跑 `mvn test`；
验收 = `openspec validate --changes` 通过 + 文档纯追加/行尾/行号实测复核 + git diff 无删除行。
5 个既有 Scenario 的 Java 行为旁证沿用归档 change 的测试套件（清单见 `tasks.md` 验收追踪表）。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 / 如何满足 |
|---|---|---|
| 1 | SRP 单一职责 | 不触及。无类改动；文档按主题追加小节，一节点只讲一个结论 |
| 2 | OCP 开闭 | 不触及。无代码扩展点变化 |
| 3 | LSP 里氏替换 | 不触及。无继承体系变化 |
| 4 | DIP 依赖倒置 | 不触及。无依赖变化 |
| 5 | ISP 接口隔离 | 不触及。无接口变化 |
| 6 | LoD 迪米特 | 不触及 |
| 7 | CARP 组合复用 | 不触及 |
| 8 | A1 `BattleSession` 边界 | 不触及。不改 `BattleSession` |
| 9 | A2 业务单例由图持有 | 不触及。无新增单例 / `getInstance()` / 容器反查 |
| 10 | A3 虚拟线程走 `VirtualExecutors` | 不触及。无新建线程或调度器 |
| 11 | A4 Nacos 无本地兜底 | 不触及 |
| 12 | A5 路由唯一归属 | 不触及。Java 的 `(peer, msgId)` 分表不变；本 change 只更正 C++ 事实描述 |
| 13 | A6 完整复刻 C++ 语义 + 文档回写 | **触及**。更正「C++ 到底有没有应答」这一事实基线；按 `移植文档沉淀规则.md` 规则 5 另开 change 登记既往缺口，并派 `doc-syncer` 回写 `SceneServerAnalysis`；不照抄 C++ 的死代码（24577 预留协议） |
| 14 | A7 实体 GUID | 不触及 |
| 15 | A8 协议/线格式 | 不触及。不改 proto、不改两种线格式 |
| 16 | A9 外部源码只读 | **触及且遵守**。`cpp_lastwar` 仅只读 Read / Grep，引用用绝对路径，未写入 |

## Risks / Trade-offs

- **历史记录仍含错误描述**：归档 change 与主 spec 旧版本在 git 历史里仍保留错误结论。
  缓解：主 spec 由本 change 的 delta 订正；归档 change 保留原貌但在 `SceneServerAnalysis`
  与本 change 中明确交叉引用「以本轮实测为准」，避免读者按旧结论行事。
- **【待确认】字样仍留在旧段落**：读者可能先读到旧段落。
  缓解：追加小节标题显式写「后续核对结论（2026-11-17）：原 §12.6 / §25.2 两点已确证」，
  并在 `details/00` 索引登记，形成从索引到新小节的直达路径。
- **回包 time 偏差未修**：将来补 RTT 时有踩坑风险。
  缓解：在追加小节里写明「C++ 用 `now - pong.time` 算 RTT；Java 当前回的是应答时刻，
  按该公式只会得到单向延迟」以及 4 处待改文件清单，供后续 change 直接取用。
- **无代码改动、无新增测试**：按 config.yaml 要求，在 `tasks.md` 中显式说明原因并留作不可测项，
  SHALL NOT 声称完整测试覆盖。

## Migration / Rollback

无数据迁移、无配置变更、无代码变更。回滚即撤销文档追加与 spec 订正，
Java 运行时行为不受任何影响。

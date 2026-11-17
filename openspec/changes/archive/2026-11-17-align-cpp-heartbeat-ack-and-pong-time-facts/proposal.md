## Why

用户要求核对上一轮 change 留下的两点【待确认】：GS→SS 心跳的场景服应答、心跳回包 time 字段偏差。
本轮对只读原件 `cpp_lastwar` 做全库实证，结论是**推翻了已归档 change 的考古结论**，而不只是确认存疑：

1. **C++ 里 GS→SS 心跳没有应答**。SceneServer 的 `CMsgHandle_Gate` 只注册 `AskRegiste`(16386)，
   其余消息统一走 `Msg_Handle_Dispath`，而该函数只对 `ReportGCMsg`(16387) 转发；16385 被直接吞掉。
   全库 `SSToGS::AskPingRet` 构造点为 0，Gate 侧 `ResetPing()` 零调用。
   归档 change `2026-10-25-align-server-to-server-heartbeat-with-cpp` 的 `design.md:10-12,50,79`
   与 `proposal.md` 写的「Scene 回 `SSToGS::AskPingRet`(24577)；Gate 收尾并 `ResetPing()`」是错误理解；
   主 spec `openspec/specs/server-to-server-heartbeat/spec.md:8,13` 的「消息与回包 SHALL 与 C++ 一致」也随之失效。
2. **回包 time 偏差真实存在**。C++ 四条应答都回显请求里的 time，接收方用 `now - time` 算完整 RTT；
   Java 四处应答都用 `System.currentTimeMillis()`，`HeartbeatTime.extract(...)` 取出的请求 time 只喂了 debug 日志。
   但 Java 接收方同样只把 time 用于 debug、健康判定不依赖它，故当前静默无害。

两点此前按规则 5 写进 `SceneServerAnalysis` 的【待确认】段落。现已通过实证核对，
SHALL 升级为确定结论并登记，不再以「存疑」状态挂着；同时按规则 5「发现既往 change 记为完成但实际有缺口，
SHALL 另开 change 登记，不静默放过」建立本 change。

## What Changes

- **只做文档与结论订正，不改任何 Java 代码**（用户裁定）。
- 建立本 change 记录两项考古结论的完整证据链与更正范围。
- 订正主 spec 的 C++ 一致性断言（走 spec delta）；Java 侧可观察行为不变。
- 按 `移植文档沉淀规则.md` 派 `doc-syncer` 同步 `SceneServerAnalysis`：
  在 `details/02` 与 `08-Java迁移代码对照表.md` 追加「后续核对」小节，
  把两点从【待确认】升级为确定结论、把 Java 的 GS→SS 应答登记为**刻意差异**，
  并交叉引用归档 change 的错误位置；`details/00` 索引登记。
- **不改写已归档 change 的 design.md / proposal.md**（历史记录），
  只在本 change 与 `SceneServerAnalysis` 里明确标注「以本轮实测为准」。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `server-to-server-heartbeat`：订正 Requirement 1 的 C++ 一致性断言与 GS→SS 回包行；
  Java 侧可观察行为不变（仍回 24577），故 5 个既有 Scenario 全部保留。

## Impact

触及的项目级约束：

- **A6（完整复刻 C++ 语义 + 文档回写）**：本轮更正的是「C++ 到底是什么」这一事实基线；
  不改动 Java 行为，因此不引入新的语义偏差，但把既有刻意差异显式化。
- **A9（外部源码只读）**：`cpp_lastwar` 仅只读引用，引用一律用绝对路径。
- **A5（路由唯一归属）**：不触及，Java 的 `(peer, msgId)` 分表不变。

**刻意偏离（按 config.yaml 要求在 Impact 显式声明）**：本 change 不含代码改动、不含新增测试。
按用户裁定的「只登记更正」范围，验收以文档一致性与 `openspec validate --changes` 为准，
并以归档 change 的既有测试套件作为「Java 行为未变」的旁证；理由与证据写在 `tasks.md`。

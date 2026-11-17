## 1. 建 change（记录两项考古更正）

- [x] 1.1 建活动 change 目录 `openspec/changes/align-cpp-heartbeat-ack-and-pong-time-facts/`，
      产出 `proposal.md`（Why / What / Capabilities / Impact）、`design.md`（证据链、决策、16 项合规表）、
      本 `tasks.md`、`specs/server-to-server-heartbeat/spec.md`（`## MODIFIED Requirements` 订正 Requirement 1）。
      落地目录：`openspec/changes/align-cpp-heartbeat-ack-and-pong-time-facts/`。
- [x] 1.2 跑 `openspec validate --changes`，勾选时记录结果与退出码。
      证据：12 passed, 0 failed（EXIT=0），本 change 在列。

## 2. 文档同步（doc-syncer，只增不覆盖）

- [x] 2.1 按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 2 派 `doc-syncer`（`subagent_type: doc-syncer`）。
      prompt SHALL 给出：
      - 本 change 目录与 `design.md` 的证据链；
      - C++ 只读原件绝对路径（根 `C:/lastWar/Server_2015021/cpp_lastwar/`）：
        `SceneServer/SSBattleMgr/Net/GateSession.cpp:10-15`、`:65-77`、
        `GateServer/GSKernel/GSKernel_MainThread.cpp:142-167`、
        `GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:47-66`、
        `GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:41-53`、
        `GateServer/GSKernel/GSKernel.cpp:105-106`、
        `CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155`、`:252`、
        `SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53`、
        `SceneServer/SSBattleMgr/SSUser.cpp:53`、
        `GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:111`、
        `CommonCPlus/Include/FBAll_Const.h:39`、`ThirdFunc/ProtoFile/GSToSS.proto:5-10`、
        `ThirdFunc/ProtoFile/SSToGS.proto:6,12`、
        `Document/knowledge-base/27-SS连接链路深潜.md:119`（2026-10-07 实测日志 `SILENT_DROP msgid=16385`）；
      - Java 侧落点：`scene-server/.../GsToSsHeartbeatHandler.java`、
        `central-server/.../GsToCsHeartbeatHandler.java`、`SsToCsHeartbeatHandler.java`、
        `common/.../ServerConnectionManager.java:752-772`、`:790-813`、`:820`、
        `gate-server/.../AskPingSSHandler.java:58`（回显请求 time 的正确对照）；
      - 要同步的文档与动作：
        1. `docs/cppToJava/battle/SceneServerAnalysis/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md`
           —— §12.6【待确认】**原文保留不删不改**；在文末追加
           「§13 后续核对结论（2026-11-17）」小节，逐条把两点升级为确定结论：
           ① C++ GS→SS 无应答（附完整证据链）、② 回包 time 偏差确证且当前无害（附 4 处待改文件清单与 RTT 风险）。
        2. `docs/cppToJava/battle/SceneServerAnalysis/08-Java迁移代码对照表.md`
           —— §25.2【待确认】原文保留；文末追加「§26 后续核对结论（2026-11-17）」小节，
           内容同上，并**澄清 §25.1 表格里没有 GS→SS 应答行**（只有「三个 handler 模块归属」标 ✅ 已对齐，
           该结论仍成立），把 Java 的 GS→SS 应答登记为刻意差异。
        3. `docs/cppToJava/battle/SceneServerAnalysis/details/00-索引与写作约定.md`
           —— 按 02 模块章节登记 §13 / §26 追加小节。
        4. `docs/cppToJava/battle/SceneServerAnalysis/01-C++消息与线程模型.md`
           —— §8 的【待确认】引用以追加方式指向新小节（只增不改、不重编号）。
        5. 交叉引用：明确标注归档 change
           `openspec/changes/archive/2026-10-25-align-server-to-server-heartbeat-with-cpp/`
           的 `design.md:10-12,50,79` 与 `proposal.md` 结论有误、以本轮实测为准；
           **SHALL NOT 改写归档 change 的任何文件**。
      - 硬性约束：回写既有 md 前先用
        `python -c "import io; s=io.open(p,encoding='utf-8',newline='').read(); print(s.count(chr(13)), s.count(chr(10)))"`
        实测每个目标文件 CR/LF，纯 CRLF 用 `\r\n` 追加、纯 LF 用 `\n` 追加；
        混合行尾不要整体规范化，交主 agent 处理。遵守 UTF-8 无 BOM、只增不覆盖。
      - 禁止改 Java、禁止 git add/commit、禁止归档、禁止写 C++ 目录（只读）。
- [x] 2.2 主 agent 复核 doc-syncer 产出：
      `git status --short` 确认改动文件清单；`git diff -- docs/ | grep -E "^-[^-]"` 应为空（纯追加）；
      python 实测 4 个文档行尾与追加前一致；逐条核对 C++ / Java 行号引用（用 `grep -n` 实测）；
      确认【待确认】原文未被改写、交叉引用指向归档 change 的错误位置。
      勾选时记录证据：命令、退出码、行尾 CR/LF 数、核对结论。
      实际证据：`git status --short` = 4 个文档 M + 本 change 目录 untracked；
      `git diff -- docs/ | grep -E "^-[^-]"` 为空（纯追加），numstat 为
      01 +20 / 08 +87 / 00 +8 / 02 +89（共 204 行新增、0 删除）；
      python 实测行尾：02 CR=0 LF=600、08 CR=0 LF=2268、00 CR=731 LF=731、01 CR=244 LF=244，
      与追加前一致（02/08 纯 LF、00/01 纯 CRLF），UTF-8 无 BOM；
      Java 行号 `grep -n` 实测：`GsToCsHeartbeatHandler.java:44`、`SsToCsHeartbeatHandler.java:50`、
      `GsToSsHeartbeatHandler.java:44`、`ServerConnectionManager.java:820`、`AskPingSSHandler.java:58`，
      与文档一致；C++ 行号在本轮核对阶段已逐条 Grep/Read 实测。
      复核修正：02 §13 开头原写「与 §12.3 不是同一套（原件行号漂移）」不准确——
      §12.3 与本轮属同一套实测体系，漂移的是更早的 §5.1/§9；已由主 agent 改为
      「与 §12.3 属同一套实测体系；§5.1 / §9 的 `:245-273` / `:115-126` 是另一批考古的漂移行号」，
      改后复测 02 仍为纯 LF。
      【待确认】原文（§12.6 / §25.2 / §8）三处均保留未改写；交叉引用覆盖归档 change
      `design.md:10-12,50,79` 与 `proposal.md` 的错误位置，且未改归档 change 任何文件。

## 3. 提交、校验与归档

- [x] 3.1 提交文档改动（本地 commit，不 push），commit message 注明本 change 名与
      「考古结论更正（无 Java 代码改动）」。
      证据：commit `6981e41c`，8 files changed / 535 insertions（4 个文档 + 4 个 change 文件，
      纯新增）；文档改动在归档 `mv` 之前已提交，符合规则 3。
- [x] 3.2 勾选本文件全部条目并补齐证据；跑 `openspec validate --changes` 并记录结果。
      证据：归档前 12 passed, 0 failed（EXIT=0），本 change 在列。
- [x] 3.3 归档 change（`git mv` 到
      `openspec/changes/archive/2026-11-17-align-cpp-heartbeat-ack-and-pong-time-facts/`），
      按 `## MODIFIED Requirements` 同步主 spec `openspec/specs/server-to-server-heartbeat/spec.md`
      的 Requirement 1（替换第 8 行的 C++ 一致性断言与第 13 行 GS→SS 回包单元格及表格后的注，
      保留全部 5 个 Scenario 与后续 2 条 Requirement）；本地 commit（不 push）。
      归档前 SHALL 确认文档改动已提交（规则 3）。
      证据：`git mv` 完成（4 个 change 文件 R / RM）；主 spec 按 MODIFIED delta 替换 Requirement 1，
      3564 → 3815 字符，纯 LF（CR=0 LF=102），3 个 Requirement / 12 个 Scenario 完整（5 + 3 + 4），
      R2 / R3 保留，新断言「Java 侧」「刻意差异」已写入；python 实测 R1 标题与正文间为 `\n\n`（换行完好）。
      `openspec validate --changes`：归档前 12 passed / 0 failed、归档后 11 passed / 0 failed（EXIT=0）。
      文档改动已于 `6981e41c` 提交，符合规则 3。

## 4. 验收追踪表（config.yaml：Scenario → 验收项）

本 change **无 Java 代码改动**，SHALL NOT 声称完整测试覆盖（config.yaml：
「Leave untestable areas unchecked with an explicit reason」）。
5 个既有 Scenario 描述的 Java 可观察行为未变，旁证沿用归档 change
`2026-10-25-align-server-to-server-heartbeat-with-cpp` 与
`2026-11-17-align-cpp-heartbeat-handler-ownership` 的既有测试套件（上一轮全量 `mvn test`
BUILD SUCCESS：common 92 / scene-server 1134 / central-server 170 等）。
本轮验收方式为「文档一致性核对 + openspec 校验」，不新增测试、不重跑 `mvn`。

| Scenario（Requirement 1） | 既有测试旁证 | 本轮验收项 |
|---|---|---|
| Gate 只给 central 与 scene 发心跳 | `common/src/test/.../common/heartbeat/ServerHeartbeatHandlersTest#gateHeartbeatTargetsMatchCpp` | 2.2 文档核对：更正小节不改动该行为描述 |
| 登录/余额服务器不再报 8193 无 handler | 同上 + `sceneHeartbeatTargetsMatchCpp` | 2.2 文档核对 |
| 同值不同义的心跳请求共存于 CentralServer | `central-server/src/test/.../centralserver/heartbeat/CentralHeartbeatHandlersTest#sameMsgIdDifferentPeerCoexist` | 2.2 文档核对 |
| 回包按来源解析 | `ServerHeartbeatHandlersTest#heartbeatResponseIdByRole` | 2.2 文档核对：GS→SS 应答已标为刻意差异 |
| Scene 补齐到 Central 的心跳 | `ServerHeartbeatHandlersTest#sceneHeartbeatTargetsMatchCpp`、`SceneServerRegistryTest` | 2.2 文档核对 |

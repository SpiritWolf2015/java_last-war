## 1. 建 change

- [x] 1.1 建活动 change `openspec/changes/align-cpp-heartbeat-pong-time-echo/`，产出
      `proposal.md` / `design.md` / 本 `tasks.md` / `specs/server-to-server-heartbeat/spec.md`
      （ADDED Requirements：1 条 Requirement + Scenario 3.1 / 3.2）。
- [x] 1.2 `openspec validate --changes` 通过，记录结果与退出码。
      证据：12 passed, 0 failed（EXIT=0），本 change 在列。

## 2. 实施 4 处回包 time 修正

> 实施前 SHALL 先跑 `grep -rn "setTime(System.currentTimeMillis())" --include=*.java .` 复核 5 处命中，
> 确认第 5 处 `central-server/.../handler/SsAskRegisteHandler.java:68` 是注册应答 curtime、**不在改动范围**。

- [x] 2.1 `central-server/src/main/java/.../centralserver/handler/GsToCsHeartbeatHandler.java:44`
      `.setTime(System.currentTimeMillis())` → `.setTime(remoteTime)`（变量在 `:39` 现成）。
- [x] 2.2 `central-server/src/main/java/.../centralserver/handler/SsToCsHeartbeatHandler.java:50`
      同上 → `.setTime(remoteTime)`（变量在 `:45` 现成）；`touchPing` 逻辑与顺序不动。
- [x] 2.3 `scene-server/src/main/java/.../sceneserver/handler/GsToSsHeartbeatHandler.java:44`
      同上 → `.setTime(remoteTime)`（变量在 `:39` 现成）。
- [x] 2.4 `common/src/main/java/.../common/connection/ServerConnectionManager.java:815-830`
      `handleHeartbeatRequest`：把 `.setTime(System.currentTimeMillis())` 改为回显
      `ping.getTime()`；把日志里已有的 `ping.hasTime() ? ping.getTime() : 0L` 提取为
      `long remoteTime` 局部变量供组包与日志复用（订正 §13.4 / §26.4 清单第 4 格的 `remoteTime` 措辞）。
- [x] 2.5 复核：`grep -rn "setTime(System.currentTimeMillis())" --include=*.java .` 只剩
      `SsAskRegisteHandler.java:68` 一处；`git diff --stat` 只含 4 个生产文件。

## 3. 补语义锁定测试（4 个，带 Scenario 编号）

> 三个 handler 用 `EmbeddedChannel` 捕获 `NetUtils.sendMsg` 写出的 ByteBuf
> （`[int32LE msgId][protobuf payload]`，参考 `AskPingSSHandlerTest#assertPingRetFrame`），
> 解析回包断言 `getTime()`；兜底路径用 Mockito mock `ChannelHandlerContext` 捕获
> `writeAndFlush` 的 `ServerMessage`，取 `getData()` 解析。请求 time 用固定常量（如 123456789L）。

- [x] 3.1 `central-server/src/test/java/.../centralserver/heartbeat/CentralHeartbeatHandlersTest.java`
      加 `scenario3_1_gsToCsPongEchoesRequestTime`（**3.1**）与
      `scenario3_1_ssToCsPongEchoesRequestTime`（**3.1**）。
- [x] 3.2 `scene-server/src/test/java/.../sceneserver/heartbeat/SceneHeartbeatHandlersTest.java`
      加 `scenario3_1_gsToSsPongEchoesRequestTime`（**3.1**）。
- [x] 3.3 `common/src/test/java/.../common/heartbeat/ServerHeartbeatHandlersTest.java`
      加 `scenario3_2_fallbackPongEchoesRequestTime`（**3.2**）：反射调 private
      `handleHeartbeatRequest(ChannelHandlerContext, byte[])`。
- [x] 3.4 每个用例 SHALL 同时断言回包 msgId/消息类型不变，且请求与回包 time 严格相等
      （SHALL NOT 用「大于 0」之类的弱断言）。

## 4. 真红验证（config.yaml：语义锁定测试必须能真的失败）

- [x] 4.1 用 python 脚本备份 4 个生产文件 → 把 4 处临时改回
      `.setTime(System.currentTimeMillis())`（第 4 处用系统时间替换局部变量）→ 跑
      `mvn -pl common,central-server,scene-server -am -Dtest=*HeartbeatHandlersTest test`
      → `try/finally` 自动恢复。
      要求：4 个 `scenario3_*` 用例全部 **FAIL**；记录每次 FAIL 的用例名与退出码。
      实际执行记录（python 脚本备份 4 个生产文件 → 替换 → 跑测试 → `try/finally` 恢复，`RESTORED=1` 已确认）：
      - 先用统一 reactor 命令，Maven 在 common 失败后中断、只记录到 1 个 FAIL；改为**分模块单独跑**（不带 `-am`）后 4 个用例全部 FAIL：
        `BROKEN/common` EXIT=1 `scenario3_2_fallbackPongEchoesRequestTime`（expected <1357924680> but was <1794909166374>）；
        `BROKEN/central` EXIT=1 `scenario3_1_gsToCsPongEchoesRequestTime`（<123456789> vs <1794909181071>）、`scenario3_1_ssToCsPongEchoesRequestTime`（<987654321> vs <1794909181015>）；
        `BROKEN/scene` EXIT=1 `scenario3_1_gsToSsPongEchoesRequestTime`（<555555555> vs <1794909226012>）。
      - 各模块其余用例在破坏态仍全绿（common 5/6、central 5/7、scene 1/2），属精确语义锁定。
- [x] 4.2 恢复后复跑同一命令，要求全部通过；记录通过数与退出码。
      证据：`RESTORED/all` EXIT=0 / BUILD SUCCESS，common 6 / scene 2 / central 7 共 15 例全绿；
      grep 复核 4 处 `setTime(remoteTime)` 与 `long remoteTime = ping.hasTime()` 均已恢复，
      全库仅剩 `SsAskRegisteHandler.java:68` 一处 `System.currentTimeMillis()`（正确排除）。

## 5. 回归验证

- [x] 5.1 定向回归：`mvn -pl common,central-server,scene-server,all-in-one -am
      -Dsurefire.failIfNoSpecifiedTests=false -Dtest=ServerHeartbeatHandlersTest,CentralHeartbeatHandlersTest,SceneHeartbeatHandlersTest,SceneServerRegistryTest,ExplicitCollectionConfigTest,AllInOneImportCoverageTest test`；
      记录完整命令、退出码、用例数。
      证据：EXIT=0 / BUILD SUCCESS；common 6、scene 2、central 7（定向共 15 例）全绿。
- [x] 5.2 全量 `mvn test` 与 `mvn clean install -DskipTests`（全量须与定向基于同一 commit）；
      记录退出码、各模块用例数、被测试树 commit hash。若出现已知的
      `CentralPeriodicTaskTest.failingTaskShallNotBlockOthers` 时序 flaky，单独重跑该测试并复跑全量，
      记录说明。
      证据：`mvn test` EXIT=0 / BUILD SUCCESS，common 93 / scene-server 1135 / gate-server 18 /
      login-server 14 / central-server 172 / balance-server 14 / robot-client 18，
      全模块 0 Failures / 0 Errors；`mvn clean install -DskipTests` EXIT=0 / BUILD SUCCESS。
      本轮未出现 `CentralPeriodicTaskTest` 时序 flaky（该用例 5/5 通过）。
      定向与全量均基于提交前同一工作树（其间无代码提交）。
- [x] 5.3 `mvn -q spotless:apply` 后 `git status --short` 确认改动范围无溢出。
      证据：7 个 Java 文件 M + change 目录 untracked，无范围外改动。

## 6. 文档同步（doc-syncer，只增不覆盖）

- [x] 6.1 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`（`subagent_type: doc-syncer`）。
      prompt SHALL 给出：本 change 目录、4 个改动文件清单、C++ 只读原件绝对路径
      （`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155`、`:252`、
      `GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:48-50`、
      `GSKernel_MainThread_SSMsgHandler.cpp:60-63`、
      `SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53`）、回归证据，以及：
      - `details/02-...选路与归属绑定.md` §13.4 与 `08-Java迁移代码对照表.md` §26.4
        的【待改文件清单】**原文保留不删不改**，在文末追加「后续实施结论（2026-11-17）」小节，
        声明 4 处已修正、给出新代码行号、回归证据与「不补 RTT 计算」的边界；
      - **追加订正**：§13.4 / §26.4 清单第 4 格「应改为 `.setTime(remoteTime)`」不准确，
        该处实际回显 `ping.getTime()`（提取为 `remoteTime` 局部变量）；
      - 澄清 `SsAskRegisteHandler.java:68` 是注册应答 curtime、全库另有第 5 处
        `setTime(System.currentTimeMillis())`，**不在本轮改动范围**；
      - `details/00-索引与写作约定.md` 按 02 模块章节登记追加小节。
      回写前 python 实测每个目标 md 的 CR/LF（02/08 纯 LF、00 纯 CRLF），按原行尾追加；
      只增不覆盖、UTF-8 无 BOM。禁止改 Java、禁止 commit/归档、禁止写 C++ 目录。
- [x] 6.2 主 agent 复核：`git diff -- docs/ | grep -E "^-[^-]"` 应为空（纯追加）；
      python 实测行尾与追加前一致；`grep -n` 复核 4 处新行号；确认【待改文件清单】原文保留。
      提交文档改动（本地 commit，注明本 change 名）。
      实际证据：`git status --short` = 4 个文档 M；`git diff -- docs/ | grep -E "^-[^-]"` 为空（纯追加），
      numstat 01 +10 / 08 +83 / 00 +13 / 02 +86（共 192 行新增、0 删除）；
      python 实测行尾：02 CR=0 LF=686、08 CR=0 LF=2351、00 CR=744 LF=744、01 CR=254 LF=254，
      与追加前一致（02/08 纯 LF、00/01 纯 CRLF），UTF-8 无 BOM；
      `grep -n` 复核 4 处新行号 44 / 50 / 44 / 818-821 与日志 826 均一致；
      §13.4 / §26.4【待改文件清单】原文保留（grep 各 1 处）；
      §14.3 第 4 格措辞订正、§14.4 `SsAskRegisteHandler.java:68` 排除项写全；
      01 §8 追加 9 行指向 §14 / §27，主 agent 复核长度合理、不收敛。

## 7. 收尾

- [x] 7.1 勾选本文件全部条目并补齐验证证据；跑 `openspec validate --changes` 并记录结果。
      证据：归档前 12 passed, 0 failed（EXIT=0），本 change 在列。
      本地 commit：第一批代码 `6758dd31`、文档同步 `fd88642e`（均未 push）。
- [x] 7.2 归档 change（`git mv` 到
      `openspec/changes/archive/2026-11-17-align-cpp-heartbeat-pong-time-echo/`），
      按 ADDED Requirements 把新 Requirement 与 2 个 Scenario 追加进主 spec
      `openspec/specs/server-to-server-heartbeat/spec.md`（既有 3 条 Requirement / 12 个 Scenario 不动）；
      归档前 SHALL 确认文档改动已提交（规则 3）。
      证据：`git mv` 完成（4 个 change 文件 R / RM）；主 spec 追加新 Requirement 与
      Scenario 3.1 / 3.2 后为 4 条 Requirement / 14 个 Scenario，3815 → 4526 字符，
      纯 LF（CR=0 LF=120），python `repr()` 实测标题与正文间为 `\n\n`；
      归档前 validate 12 passed / 0 failed、归档后 11 passed / 0 failed（EXIT=0）；
      文档改动已于 `fd88642e` 提交，符合规则 3。
- [x] 7.3 最终本地 commit（不 push），报告 commit hash 与「未推送，由你推送」。

## 8. 验收追踪表

| Scenario | 验收任务 | 测试位置 |
|---|---|---|
| 3.1 | 2.1 / 2.2 / 2.3 / 3.1 / 3.2 / 4.1 / 5.1 | `CentralHeartbeatHandlersTest#scenario3_1_gsToCsPongEchoesRequestTime`、`#scenario3_1_ssToCsPongEchoesRequestTime`、`SceneHeartbeatHandlersTest#scenario3_1_gsToSsPongEchoesRequestTime` |
| 3.2 | 2.4 / 3.3 / 4.1 / 5.1 | `ServerHeartbeatHandlersTest#scenario3_2_fallbackPongEchoesRequestTime` |

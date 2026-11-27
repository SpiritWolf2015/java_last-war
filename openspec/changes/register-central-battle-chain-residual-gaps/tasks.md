# Tasks：register-central-battle-chain-residual-gaps（登记态，待实施）

本 change 由活动 `activate-battle-full-chain` 实施阶段「不静默扩范围」派生的越界登记，
按 `移植文档沉淀规则.md` 规则 5 建立。2026-11-27 用户裁定本轮**只建登记态 change**：
以下为**实施阶段**清单，全部未勾选；本轮 SHALL NOT 写任何 Java 代码、SHALL NOT 改配置、
SHALL NOT 回写知识库。

## 0. 实施前实证复核（防止其它 change 已顺手处理）

- [ ] 0.1 全库 Grep 复核 `CentralBattleConfiguration` 仍零调用（仅类声明 + 归档文档）。
- [ ] 0.2 复核 `SsToCsHeartbeatHandler.sceneServerRegistry` 仍零注入、
  `:56` 的 `!= null` 静默短路仍在。
- [ ] 0.3 复核 `ProcessMatchingTask` / `waitingPlayers` 队列仍是 C++ 无对应的自造路径，
  `CentralRuntimeBootstrap` 仍注册第三个 periodicTask。
- [ ] 0.4 复核 `scene-server` 全库 `basegsid` 仍零命中。

## 1. 实施阶段前置动作

- [ ] 1.1 删除本 change `.openspec.yaml` 的 `skip_specs: true`，补对应 spec delta
  （心跳注册接线 / 死代码清零 requirement，各含 `#### Scenario:`），
  每个 Scenario SHALL 在本文件有对应命名验收项 / 测试任务。
- [ ] 1.2 按 `移植文档沉淀规则.md` 完成 C++ 考古（token=`cs`），确认自造队列在 C++
  全库确无调用点，SHALL NOT 把未实证行为写成确定结论。

## 2. 死工厂治理（D2 / A6）

- [ ] 2.1 删除 `central-server/.../config/CentralBattleConfiguration.java`，
  同步清理 import 引用；落点：`config/`。
- [ ] 2.2 复核删除后 `InjectionAnnotationMigrationTest` 的 `@Named` / `@Inject` import
  文件下限断言（该门禁统计全库规模，删除合法文件 SHALL 同步调整下限并注明原因）。

## 3. 心跳注册接线（D3 / A4 / A5）

- [ ] 3.1 给 `SsToCsHeartbeatHandler` 补 `configure(SceneServerRegistry)`，
  删除 `:56` 的 `!= null` 静默短路；落点：`handler/`。
- [ ] 3.2 `CentralRuntimeBootstrap` 用与 `MatchmakingService` / `SsAskRegisteHandler` /
  `BattleManager` 共享的同一 `SceneServerRegistry` 实例调用该 configure；落点：`bootstrap/`。
- [ ] 3.3 新增定向测试：SS 心跳后 `touchPing` 刷新 `lastPingTimeMillis`，
  60s 阈值内 `selectLeastLoadedSsid()` SHALL 仍可选中该实例；落点：`connection/` 与 `handler/`。

## 4. 自造队列评估与清理（D4 / A6）

- [ ] 4.1 按 1.2 的 C++ 结论评估 `ProcessMatchingTask` / `waitingPlayers` 删除的下行影响，
  SHALL 单独评估行为变更、SHALL 同步 `CentralProcessGraphSmokeTest` 断言；
  落点：`bootstrap/`、`service/` 与 `handler/`。
- [ ] 4.2 若确认删除，SHALL 同步清理 `MatchmakingHandler` 的 JSON 命令路径与
  `CentralProcessGraphEntry` 的第三个 periodicTask 注册；SHALL NOT 留下死代码。

## 5. 全量回归与文档沉淀

- [ ] 5.1 `mvn clean test` + `python scripts/ci/check_all.py`（9 步）+
  `openspec validate --changes` / `--specs` + `git diff --check`。
- [ ] 5.2 若产生 C++ 语义结论，派 `doc-syncer`（token=`cs`）回写
  `docs/cppToJava/servers/central/`；无 C++ 语义变更的部分 SHALL 在归档说明注明。
- [ ] 5.3 逐阶段本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后归档。

## 6. 真机联调【待确认】

- [ ] 6.1 真机 robot-client 全流程联调，实证 `AskRegisteRet.basegsid` 的 SS 侧消费口径
  与心跳刷新后的建战选路；**【待确认】** AI 无法代跑，保留未勾选。

## 约束

- 新增 / 修改的 Java 文件 SHALL 一文件一主体，SHALL NOT 用 lambda / 方法引用 /
  匿名类 / enum-switch（A10）。
- SHALL NOT 引入 `getInstance()` / 容器反查 / 反射字段注入（A2）。
- 激活链路 P1 结构变更 SHALL 按停服更新发布，SHALL NOT 走热更 patch。
- C++ 与 Unity 目录只读，SHALL NOT 写入。

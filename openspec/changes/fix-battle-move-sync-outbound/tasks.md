# Tasks（修复战斗移动同步回推丢失）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 客户端日志 + gate/SS 日志实证：上行正常、服务端位置推进正常、下行 15/14 全丢。
- [x] 0.2 临时诊断日志实证 `gateServerManager == null` 导致 `sendToUser` 静默失败，并还原诊断日志。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `EnhancedBattleSessionManager` 构造器增 `GateServerManager` 参数并赋值；
      `SceneRuntimeConfiguration.enhancedBattleSessionManager` 工厂签名同步；
      `SceneRuntimeBootstrap` 提前构造 `gateServerManager` 并显式传入；
      同步 2 个直接构造的既有测试。
- [x] 1.2 新增 `BattleMoveSyncOutboundWiringTest`（3 例）：锁定装配接线、启动壳源码锁、
      单播真实投递；**真红验证**：工厂传 null 后 `Failures: 2`。
- [x] 1.3 运行实证：`python scripts/lastwar.py build` + `run`，注入带 `usernetinfo`
      的 6 人 `CreateBattle`（`battleId=99999`，以真实 gate 客户端连接 `session=1049`
      作 `gcnid`），gate 日志出现 `Forwarded message 15 to client 1049` 24475 次、
      `14` 3332 次；SS 无相关 ERROR。修复前该计数为 0。

## 2. 验证与收尾

- [x] 2.1 定向测试、真红、全量 `mvn test`（1773 例 0 失败）、
      `python scripts/ci/check_all.py` 12 步全绿、
      `openspec validate --changes --specs` 161 passed 0 failed；
      据实补记 design 实施复核、勾齐 tasks。
- [x] 2.2 按 `移植文档沉淀规则.md` 第 4 节判定：本轮是去 Spring Boot 后的 Java 装配缺口，
      无 C++ 语义变更，不同步对应服务器知识库，不派 `doc-syncer`。
- [ ] 2.3 `openspec archive fix-battle-move-sync-outbound -y` 同步主 spec 并回填 Purpose，
      归档产物本地 commit（不 push）。

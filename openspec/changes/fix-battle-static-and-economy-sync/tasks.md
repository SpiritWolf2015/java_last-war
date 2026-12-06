# Tasks（补齐战斗开局经济与时间同步）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 客户端日志 + gate/SS 日志实证：静态建筑已创建并下发、49/235/129 全局 0 次、
      `Handle Error msgid: 12` 与客户端资源缺失。
- [x] 0.2 C++ / Unity 交叉验证：`SSBattle.cpp:404-410`、`SSBattle.cpp:553-562`、
      `SSBattle_Scene.cpp:135-160`、`SSHero.cpp`、`SS_DelayConfig.xml`、
      `OnNetMsg_NotifyCurCP` / `NotifyBattleDelayTime` / `NotifyBattleSpanTime` /
      `GameTimeData.UpdatePlayTime`。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `BattleServiceConsts` 增 `DEFAULT_PERSONAL_CP = 400 * 1000`；
      `BattleService.bootstrapBattleWorldIfNeeded` 创建英雄后初始化 `personalCp`
      并 `notifyCurCp`，收尾调用开局 `BattleDelayTime` 广播。
- [x] 1.2 `BattleReconnectSnapshotService` 增 `sendInitialBattleDelayTimeToAll()` 与
      `tickBattleRushTiming(long)`，复用既有两组包语义，解锁瞬间广播 `BattleSpanTime`。
- [x] 1.3 tick 接线：`BattleTickDispatcher` 增 `dispatchRushTimingTick` 并持有承载者，
      `BattleAssembler` 传参；`BattleSession.processRushTimingTick` 单行 facade；
      `BattleLifecycleCoordinator.updateBattleState` 调用。
- [x] 1.4 新增 `BattleOpeningEconomySyncTest`（5 例）：常量与 C++ 对齐、英雄 CP 初始化、
      `CurCP`(49) / `BattleDelayTime`(235) / `BattleSpanTime`(129) 下发、
      tick 解锁只广播一次、全链路接线源码锁；
      **真红验证**：回退 5 处修复后 `Failures: 5`，恢复后重绿。

## 2. 验证与收尾

- [x] 2.1 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle`
      （`battleId=88900`，gate 客户端 `session=1051`）后 gate 日志出现
      `17:15:41.125 Forwarded message 49`、`17:15:41.138 Forwarded message 235`、
      `17:15:56.146 cannot forward message 129`（+15s 解锁时刻到达 Gate）；
      修复前 49/235/129 全局计数均为 0。
- [x] 2.2 定向测试、真红、全量 `mvn test`（BUILD SUCCESS）、
      `python scripts/ci/check_all.py` 12 步 ALL CHECKS PASSED、
      `check_docs.py` violations=0（新增 details 文档补 frontmatter）、
      `openspec validate --changes --specs` 162 passed 0 failed；
      据实补记 design 实施复核、勾齐 tasks。
- [x] 2.3 按 `移植文档沉淀规则.md` 判定本轮为 C++ 开局语义移植，派 `doc-syncer`
      回写 ss 知识库：新增 details 02 文档 + 5 处索引/对照表/主文档追加，
      #1 客户端资源缺失按【待确认】留档。
- [x] 2.4 `openspec archive fix-battle-static-and-economy-sync -y` 同步主 spec、
      回填 Purpose，归档产物本地 commit（不 push）。

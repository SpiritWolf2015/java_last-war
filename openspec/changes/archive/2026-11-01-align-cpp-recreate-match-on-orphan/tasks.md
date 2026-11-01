## 1. 战斗类型字段

- [x] 1.1 改 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/model/Battle.java`：
      新增 `private BattleType battleType;`（null = 未登记）+ getter/setter，Javadoc 注明「null 时孤儿回收跳过」
- [x] 1.2 改 `central-server/.../battle/BattleManager.java`：新增 `setBattleType(long battleId, BattleType type)`

## 2. 建战入口写入类型

- [x] 2.1 改 `central-server/.../service/MatchmakingService.java`：`registerBattleSnapshot` 之后
      `battleManager.setBattleType(battleId, BattleType.Match)`（与下发 SS 的 `eBattleType_Match` 一致）；
      落点 `MatchmakingService.java:564`

## 3. 孤儿清除后的玩家状态回收

- [x] 3.1 改 `BattleManager`：新增 `takeOrphanBattle(long)` 返回被移除的战斗；`removeOrphanBattle` 委托它
- [x] 3.2 新增 `recycleMatchPlayers(Battle)`：仅当 `battle.getBattleType() == BattleType.Match` 时执行
- [x] 3.3 逐玩家：取 `UserStatusService.getUserInfoObject` → `user.getBattleInfo()`；取不到则跳过
- [x] 3.4 在线 → `changeTypeWithState(Match, Wait)`；离线 → `info.clear(2)`——`changeTypeWithState(Free, …)` 会被
      `UserBattleInfo` 以 C++ `Assert(type != eBattleType_Free)` 拒绝，回到空闲必须走 `clear(2)`（对齐 C++ `CSBattle.cpp:249`）
- [x] 3.5 若 `MatchMgr` 可用且玩家仍在队伍中：离线 → `teamStopMatch` + `userRemoveTeam`；在线 → `userStopTeam`
- [x] 3.6 回收动作记 info 日志（含 battleId、玩家数），不结算、不通知 SceneServer

## 4. 测试

- [x] 4.1 新增 `central-server/src/test/.../battle/BattleManagerMatchRecyclerTest.java`：
      在线玩家回 Match/Wait / 离线玩家回 Free/Free / 非 Match 类型不动 / 类型为 null 跳过 / 玩家信息不可得不抛异常
- [x] 4.2 确认既有 `BattleReconciliationServiceTest`、`MatchmakingServiceCreateBattleTest` 仍通过

## 5. 验证

- [x] 5.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 5.2 定向回归：
      `mvn -pl central-server "-Dtest=BattleManagerMatchRecyclerTest,BattleReconciliationServiceTest,MatchmakingServiceCreateBattleTest" test`
- [x] 5.3 全模块：`mvn test`
- [x] 5.4 `openspec validate align-cpp-recreate-match-on-orphan` 通过

## 6. 收尾

- [x] 6.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`（§13.8 评估结论落为已实施；
      类型来源决策与理由；08 对照表对应行改 ✅）
- [x] 6.2 复核后提交（不 push）并归档

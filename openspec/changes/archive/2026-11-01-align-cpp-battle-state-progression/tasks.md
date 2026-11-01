## 1. BattleManager 状态推进与回滚

- [x] 1.1 新增 `markPlayersAsync(long battleId)`：逐玩家取 `UserStatusService.getUserInfoObject` →
      `getBattleInfo()`；状态非 Wait 时记 warn；`changeState(Async)` + `changeBattleId(battleId)`
      （对齐 C++ `CSBattle.cpp:120-127`）
- [x] 1.2 新增 `markPlayersInBattle(long battleId)`：`changeState(Play)`（对齐 `CSBattle.cpp:230-231`）
- [x] 1.3 新增 `rollbackPlayersToWait(long battleId)`：`changeTypeWithState(Match, Wait)` + `changeBattleId(0)`
- [x] 1.4 战斗不存在或玩家信息不可得时跳过该玩家，不抛异常

## 2. 建战下发前后

- [x] 2.1 改 `central-server/.../service/MatchmakingService.java` 的 `sendCreateBattleToScene`：
      **发送前**调用 `battleManager.markPlayersAsync(battleId)`
- [x] 2.2 发送失败（含「选不到可用实例」分支）时调用 `battleManager.rollbackPlayersToWait(battleId)`

## 3. 建战回包处理

- [x] 3.1 改 `central-server/.../handler/CreateBattleResponseHandler.java`：注入 `BattleManager`
- [x] 3.2 `rst=true` → `markPlayersInBattle(battleId)`（对齐 `CSBattleMgr_SSMsg.cpp:64` 的 `OnCreate`）
- [x] 3.3 `rst=false` → `rollbackPlayersToWait(battleId)` + `destroyBattle(battleId)`
      （对齐 `CSBattleMgr_SSMsg.cpp:62-65` 的 `Abort` + erase）

## 4. 测试

- [x] 4.1 新增 `central-server/src/test/.../battle/BattleManagerBattleStateProgressionTest.java`：
      Async 推进 + battleId 写入 / Play 推进 / 回滚到 Wait 且 battleId 归零 / 战斗不存在不动 / 玩家信息不可得不抛异常
- [x] 4.2 确认既有建战与匹配相关用例仍通过（含 `MatchmakingServiceCreateBattleTest`）

## 5. 验证

- [x] 5.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 5.2 定向回归：
      `mvn -pl central-server "-Dtest=BattleManagerBattleStateProgressionTest,MatchmakingServiceCreateBattleTest,BattleManagerMatchRecyclerTest" test`
- [x] 5.3 全模块：`mvn test`
- [x] 5.4 `openspec validate align-cpp-battle-state-progression` 通过

## 6. 收尾

- [x] 6.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`（C++ 三态原型、Java 落点、
      「发送失败回滚」这条 C++ 无对应物的刻意补齐）
- [x] 6.2 复核后提交（不 push）并归档

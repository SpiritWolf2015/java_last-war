## 1. 异步态时间戳

- [x] 1.1 改 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/model/Battle.java`：
      新增 `private Long asyncSinceMillis;`（null = 不在异步态）+ getter/setter
- [x] 1.2 改 `BattleManager.markPlayersAsync`：推进玩家状态后 `battle.setAsyncSinceMillis(now)`
- [x] 1.3 改 `BattleManager.markPlayersInBattle`：置 `asyncSinceMillis = null`（进入 Play 不再是异步态）

## 2. 超时兜底

- [x] 2.1 改 `BattleManager`：新增阈值字段（`@Value("${lastwar.battle.async-timeout-millis:30000}")`，
      非法值回退默认 30 秒）
- [x] 2.2 新增 `rollbackExpiredAsyncBattles()`（public，供定时任务与测试调用）：扫描战斗表，
      超过阈值 → `rollbackPlayersToLobby` + `destroyBattle` + warn
- [x] 2.3 `init()` 中把该任务注册到既有 `central-battle-manager` 调度器（周期 5 秒）
- [x] 2.4 `@PreDestroy` 中取消该任务

## 3. 推进点顺序修正

- [x] 3.1 改 `central-server/.../service/MatchmakingService.java`：把 `markPlayersAsync` 从
      `sendCreateBattleToScene` 内移到「`registerBattleSnapshot` 之后」（战斗已登记才推得动）
- [x] 3.2 保留三条失败出口的回滚调用（此时未推进则为 no-op，保留作防御）

## 4. 测试

- [x] 4.1 新增 `central-server/src/test/.../battle/BattleManagerAsyncTimeoutTest.java`：
      超时 → 回滚 + 销毁 / 未超时不动 / 无异步时刻的战斗不动 / 默认阈值生效
- [x] 4.2 新增用例：`markPlayersAsync` 写入时刻、`markPlayersInBattle` 清空时刻

## 5. 验证

- [x] 5.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 5.2 定向回归：
      `mvn -pl central-server "-Dtest=BattleManagerAsyncTimeoutTest,BattleManagerBattleStateProgressionTest,MatchmakingServiceCreateBattleTest" test`
- [x] 5.3 全模块：`mvn test`
- [x] 5.4 `openspec validate add-async-state-timeout-guard` 通过

## 6. 收尾

- [x] 6.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`：登记为**刻意补齐**
      （C++ `m_ifAsync` 未置 true / `IfAsync()` 仅统计 / 无超时扫描），并写入推进点顺序修正
- [x] 6.2 复核后提交（不 push）并归档

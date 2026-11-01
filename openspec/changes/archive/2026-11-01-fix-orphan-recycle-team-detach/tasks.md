## 1. 代码修正

- [x] 1.1 改 `central-server/.../battle/BattleManager.java` 的 `recycleMatchPlayers` 离线分支：
      移除 `matchMgr.userRemoveTeam(player)`，保留 `matchMgr.teamStopMatch(player)` 与 `info.clear(2)`
- [x] 1.2 在分支内注释写明：该调用恒被 `MatchMgr.java:155` 的 Match/Wait 校验拒绝，
      C++ 亦为先 `Clear(2)`（`CSBattle.cpp:249`）再 `UserRemoveTeam`，同样无效

## 2. spec 修正

- [x] 2.1 delta spec（MODIFIED）：离线玩家场景由「SHALL NOT 残留任何匹配队伍归属」改为
      「SHALL 尽力把队伍移出匹配列表；仍不可移除时以状态清空为准，不判失败」

## 3. 验证

- [x] 3.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 3.2 定向回归：`mvn -pl central-server "-Dtest=BattleManagerMatchRecyclerTest,BattleReconciliationServiceTest" test`
- [x] 3.3 全模块：`mvn test`
- [x] 3.4 `openspec validate fix-orphan-recycle-team-detach` 通过

## 4. 收尾

- [x] 4.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/` §13.9.6（解除该条待确认，
      登记「MatchTeam 仍在 allTeamMap / userRemoveTeam 恒被拒 / 离线归属为尽力而为」）
- [x] 4.2 复核后提交（不 push）并归档

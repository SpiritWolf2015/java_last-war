## 1. 修正广播的战斗状态值

- [ ] 1.1 `broadcastBattleStateChange` 的 `state` 参数改为 `BattleState`，内部用 `getCode()`
- [ ] 1.2 进入选符文（BattleService:314、:441）：`4` → `BattleState.SELECTING_RUNE`
- [ ] 1.3 进入加载（BattleService:426、:459）：`3` → `BattleState.LOADING`
- [ ] 1.4 进入开打（BattleService:730）：`5` → `BattleState.IN_PROGRESS`
- [ ] 1.5 战斗结束（BattleService:556）：`7` → `BattleState.FINISHED`，并删掉错误注释
- [ ] 1.6 `BattleReconnectAssembler.mapBattleState` 委托 `BattleState.getCode()`，消除第二份映射

## 2. 单测

- [ ] 2.1 新增 `BattleStateProtoCodeTest`：锁定 0/1/2/3/4 映射，并断言 `mapBattleState` 与之一致

## 3. 回归

- [ ] 3.1 `mvn -pl scene-server -Dtest=BattleStateProtoCodeTest test` 通过
- [ ] 3.2 全量 `mvn test` BUILD SUCCESS
- [ ] 3.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 3.4 重启 all-in-one，端到端探针：加载完成(16520) 后收到 `BattleStateChange state=3`
      （日志 `Broadcast battle state change: ... state=3`）
- [ ] 3.5 Unity 复测：加载进度条走完后 SHALL 跳转到战斗场景

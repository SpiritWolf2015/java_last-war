## 1. 移除人数门槛

- [x] 1.1 删除 MatchmakingService.createBattle 中 players.size() < 2 的校验与对应 warn
- [x] 1.2 保留 SceneServer 就绪判断与 5 秒节流告警，注释说明这是 C++ GetMiniBattleNumSS() 的等价分支

## 2. 测试

- [x] 2.1 新增测试：1 名真人 + 5 个 AI 时 createBattle 不因人数返回 false
- [x] 2.2 mvn -pl central-server test 全量通过（61 个用例）

## 3. 逐跳验证（重启 all-in-one 后单人匹配）

- [x] 3.1 全量 mvn install -DskipTests 完成
- [x] 3.2 第一跳：central 日志出现 createBattle 与 Sent CreateBattle to SceneServer
- [x] 3.3 第二跳：scene 日志出现 CreateBattleResponse success=true（battleId=1792828771403）
- [ ] 3.4 第五跳：进入战斗（选英雄 / 加载完成 16520）——已进选英雄 UI，但账号无英雄可选，
      由后续 change 处理英雄数据来源

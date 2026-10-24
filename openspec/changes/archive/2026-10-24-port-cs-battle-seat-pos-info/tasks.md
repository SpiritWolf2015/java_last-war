## 1. 数据补齐

- [x] 1.1 `PlayerQueueInfo` 增加 `headId` / `gold` 字段与 getter/setter
- [x] 1.2 `onBattleMatched` 组装参战列表时填充 headId（CsMatchPlayer）与 gold（User）

## 2. 下发座位信息

- [x] 2.1 `buildBattleSeatPosInfo(players, aiRobots)`：真人 seat 1..N + AI 按座位号，字段对齐 C++ CSBattle.cpp:91-130
- [x] 2.2 `sendBattleSeatPosInfo(...)`：OrderPostToGC(24581, othermsgid=9) 经 Gate 下发
- [x] 2.3 `createBattle` 成功路径中，与 BattleBaseInfo(8) 一起发给每个真人玩家

## 3. 单测

- [x] 3.1 `MatchmakingServiceBattleSeatPosInfoTest`：1 真人 + 5 AI 的座位内容（msgid/pos/guid/nickname/ifmaster/ifready/gold）对齐 C++
- [x] 3.2 同测试断言真人 seat 与 `CSToSS.CreateBattle` 下发的 seat/guid 一致

## 4. 回归

- [x] 4.1 `mvn -pl central-server -Dtest=MatchmakingServiceBattleSeatPosInfoTest test` 通过（2/2）
- [x] 4.2 全量 `mvn test` BUILD SUCCESS（common 44、scene-server 920、gate-server 2、central-server 97）
- [x] 4.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 4.4 重启 all-in-one：`Sent BattleSeatPosInfo to nsid 1003, seats=6`
- [x] 4.5 端到端探针（BS 取 token → GS 登录 → 8280/8284 匹配 → 收 8 → 发 16386 → 收 9 → 发 16505）：
      客户端收到 6 条座位（真人 pos=1 guid=1 nick=Nick_1 headid=1 gold=6；AI pos=2..6 guid=900000002..900000006
      nick=AI-2..AI-6 gold=0，ifmaster=false、ifready=true），服务器 `trySelectHero ok: userId=1, pos=1, heroId=10002`
      并回广播 msgId 28（NotifyTryToChooseHero）
- [x] 4.6 Unity 客户端复测：选英雄界面点击英雄不再报 `Argument cannot be null. Parameter name: key`，能正常选中并进入加载（用户确认：已能成功选择英雄）

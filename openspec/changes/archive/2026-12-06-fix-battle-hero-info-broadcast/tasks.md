# Tasks（补齐开局英雄信息广播与战绩同步）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 用户局日志实证：49/235/129 已下发，55/47/48/96 全 0。
- [x] 0.2 临时抓包 `CurCP` payload（`083110711880b5182000` → person_cp=400000）并还原诊断代码。
- [x] 0.3 C++ / Unity 交叉验证：`SSBattle.cpp:413-420/940`、
      `SSBattle_MsgPoster.cpp:54-88`、`SSGameUnit.cpp:530-543`、`SSHero.cpp:1982-1994`、
      `CGLCtrl_GameLogic_MsgHandler.cs:2233-2253`、`GamePlayWindow.cs:380-390`、
      `BattleingData.cs:85-105/147`、`GSToGC.proto:566-592/1278-1297`。
- [x] 0.4 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `BattleService.bootstrapBattleWorldIfNeeded` 收尾调用
      `broadcastBattleHeroInfoSnapshot()`。
- [x] 1.2 `BattleNotifyService` 新增 `notifyHeroKills` / `notifyCurDeadTimes`，
      组 47/48 后走 `sendMsgToAllWatcher`。
- [x] 1.3 `UnitBroadcastListener.onDead` / `syncPlayerKill` 接入 48/47。
- [x] 1.4 新增定向测试（开局广播接线、47/48 组包与链路），**真红验证**后恢复重绿。

## 2. 验证与收尾

- [x] 2.1 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle` 后
      gate 日志 SHALL 出现 `Forwarded message 55`，并在击杀/死亡场景出现 47/48。
- [x] 2.2 定向测试、全量 `mvn test`、`python scripts/ci/check_all.py`、`check_docs.py`、
      `openspec validate --changes --specs`；据实补记 design、勾齐 tasks。
- [x] 2.3 按 `移植文档沉淀规则.md` 判定需要 `doc-syncer` 回写 ss 知识库（token `ss`），已派并复核。
- [x] 2.4 `openspec archive fix-battle-hero-info-broadcast -y` 同步主 spec、
      回填 Purpose，归档产物本地 commit（不 push）。

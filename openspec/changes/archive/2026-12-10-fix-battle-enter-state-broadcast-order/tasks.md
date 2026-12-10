# Tasks（入场状态广播顺序）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与取证

- [x] 0.1 用户实证（同一 Unity exe 连 C++ 无摇杆 NRE）推翻上一轮「客户端固有缺陷」定性。
- [x] 0.2 C++ / Unity / 日志只读取证：`SSBattle.cpp:302-442`（`:428-436` 逐座位 OnAppearInSight、`:438` SetBattleState）、`:144-162` BroadMsgToGC、`SSBattle_MsgPoster.cpp:260-304`；`CGLCtrl_GameLogic_MsgHandler.cs:3116-3200` / `:3281-3420` / `VirtualStickUI.cs:130`；`gate-server.log` 18:59:40.829(state=3) 与 18:59:48.188(首个 12) 的 7.36 秒窗口；`scene-server.log` 无 ERROR。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `BattleService.enterInProgress` 把 `broadcastBattleStateChange(IN_PROGRESS)` 移到 `bootstrapBattleWorldIfNeeded` 之后，并加 bootstrap 耗时日志。
- [x] 1.2 新增定向测试 `BattleServiceHeroAppearNotifyTest#goAppearShouldBeSentBeforePlayingStateBroadcast`，断言 GOAppear(12) 早于 state=3(10)；**真红验证**：把广播移回 bootstrap 之前时 `expected: <true> but was: <false>`。

## 2. 验证与收尾

- [x] 2.1 入场相关定向测试集全绿（10 个 GOAppear 用例 + BattleService*/BattleMessageService*/BattlePhase*/CreateBattleThreadStartOrderTest/AiHeroSelectPhaseTest 等）。
- [x] 2.2 `python scripts/ci/check_all.py` 12 步全绿。
- [x] 2.3 按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 ss 知识库（含对上一轮错误定性的订正段落）。
- [x] 2.4 `openspec archive` 同步主 spec、回填 Purpose、本地 commit（不 push）。

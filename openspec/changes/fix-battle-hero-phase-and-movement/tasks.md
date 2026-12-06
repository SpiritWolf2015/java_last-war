# Tasks（修复选英雄阶段与战斗移动）

> 用户 2026-12-06 裁定：三个现象一起修。仅本地 commit，**SHALL NOT `git push`**。
> #1 属 C++ 语义移植，收尾 SHALL 由 doc-syncer 以 token `ss` 回写知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 运行日志实证三个现象与 C++ 原件语义（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 批次 A（#3 AI 英雄差异化）— 已完成，commit `c32d84ad`

- [x] 1.1 `scene-server/.../bootstrap/SceneRuntimeBootstrap.java`、
      `scene-server/.../config/SceneServiceConfiguration.java`、
      `scene-server/.../battle/service/BattleService.java`：启动壳构造
      `BattleHeroTypeAssigner` 并显式注入 `BattleService`，构造器增参数赋值。
      各文件仍单顶层类型（A10）、无 lambda / 匿名类 / switch（对应 spec A1）。
- [x] 1.2 新增门禁测试：锁定装配接线与「AI 英雄类型不全相同」；
      **真红验证**：移除注入后 SHALL FAIL（全部回退 10001）。
- [x] 1.3 验证：定向测试、真红、`mvn -pl scene-server -Dtest=... test`、
      `python scripts/ci/check_all.py` 12 步、`python scripts/ci/check_java_size.py --all`、
      `python scripts/ci/check_hotswap_shape.py --all`、本地 commit（不 push）。

## 2. 批次 B（#1 移植 AI 选英雄阶段）

- [x] 2.1 在 `scene-server/.../battle/system/AiHeroSelectTickSystem.java`、
      `.../battle/model/AiHeroSelectState.java`、`.../battle/system/AiHeroSelectConsts.java`
      新增 AI 选英雄阶段驱动（单文件单主体、`InBattleService` / `InBattlePojo`、A10 合规），
      由既有 `BattleService.advanceBattlePhase` 的 100ms 心跳挂点调用；
      状态随 `BattleInfo` 走，SHALL NOT 放进程级全局表。
- [x] 2.2 `BattleMessageService.handleCreateBattle` 不再把 AI 直接标 `heroChoosed=true`；
      复用 `selectHeroDeadline`，广播 `NotifyTryToChooseHero` / `NotifyBattleHeroInfo`，
      回写 `characterTypeId`，全选/超时推进下一阶段（对齐 `SSBattle.cpp:206-285`）。
- [x] 2.3 新增定向测试覆盖 AI 试选/最终选定/超时推进，
      **真红验证**：恢复「AI 建战即已选」后 SHALL FAIL（对应 spec B1）。
- [x] 2.4 验证同上，本地 commit（不 push）。

## 3. 批次 C（#2 战斗移动链路）

- [ ] 3.1 排查并修复 AI 英雄行为树未产出移动输入与真人移动上行链路的服务端缺口
      （对应 spec C1），**真红验证**：移除修复后 SHALL FAIL。
      **本轮实测未定位到可修的服务端点，SHALL NOT 记为已完成**：
      - 上行链路完整：`SceneMessageForwarder` 已注册 16409/16410；
        `ReportGCMsgHandler.handleMoveDir/handleMovePos` → `submitPlayerMessageByUser`
        → `AskMoveDir/AskMovePosMessageHandler` → `BattleMovementMessageService` 全链路已接线；
        本次战斗 gate 无任何 `Gate->Scene forwarded: otherMsgId=16409/16410` ⇒ 客户端未发指令。
      - 客户端主控核验：`UserBaseInfo.guid = user.getUserId()` 与
        `CreateBattle.guid = player.getPlayerId()` 同源（均为 1）；
        `GOAppear.masterguid` 同为 1；Unity `IfTypeHero(10001/10002)` 落在英雄区间；
        `BattlePhaseAppService` 在 LoadComplete 后已 `sendReconnectWorldSnapshots`。
      - AI 侧：`RobotAiSystem.tick` 每 100ms 由 `BattleRobotAiTickSystem` 驱动，
        `BattleWorldLifecycleService.registerUnit` 会 `ensureRobotBehaviorTreeForHeroIfNeeded`，
        `GameObject.activate` 在 `BattleUnitCombatService` 初始化时已调用；
        日志中 AI 英雄无 `AskMovePos`，小兵/野怪才有 `AiBehaviorService MoveTar`。
      ⇒ 剩余方向：Unity 侧 `VirtualStickUI` 摇杆启用条件（依赖 `LocalPlayer.EntityFSMMoveSpeed`）
        与配置驱动行为树（`RobotAICfg` 的 MoveByPath 分支）条件，需客户端联调日志或下一轮深挖。
- [ ] 3.2 运行实证：`python scripts/lastwar.py build` 后启动 `all-in-one`，
      注入 `CreateBattle` 或由 Unity 联调，日志 SHALL 出现英雄移动相关记录且无 ERROR。
      （批次 A/B 的运行实证已完成，见 design 实施复核；C1 的英雄移动记录仍待验证。）
- [ ] 3.3 验证同上，本地 commit（不 push）。

## 4. 收尾与归档

- [ ] 4.1 全量 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes --specs` 全绿；据实补记 design 实施复核、勾齐 tasks。
- [ ] 4.2 派 `doc-syncer`（token `ss`）回写 #1 的 C++ 语义结论，提交文档。
- [ ] 4.3 `openspec archive fix-battle-hero-phase-and-movement -y` 同步主 spec，
      归档产物本地 commit（不 push）。

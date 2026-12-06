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

- [x] 3.1 排查并修复 AI 英雄行为树未产出移动输入与真人移动上行链路的服务端缺口
      （对应 spec C1），**真红验证**：移除修复后 SHALL FAIL。
      **根因（装配期能力域缺失）**：`BattleUnitFactory.createHero` 未把工厂持有的
      `BattleCapabilityBundle` 传入 `Hero` 构造器，而同文件 `createNpc` 已正确传入。
      英雄的 `identity` / `configLookup` / `messageGateway` / `playerIntent` 等能力域全为 null：
      - `RobotHeroBehaviorTreeUtils.createForHero` 的 `identity != null && config != null`
        前置条件不满足，回退 Java 兜底树 `HeroRobotBT`（诊断实证树名）；
        兜底树只有索敌 20 米内的追击分支，而出生点相距约 16000 世界单位 ⇒ 恒 Idle；
      - 配置树 `HeroRobotBT-Cfg` 的「进攻」分支（`un32ID=10004`, 90005 mode=1）无法使用；
      - 行为树动作 `RobotMoveByPathAction.submitMove` 依赖能力域，一律 FAILURE；
      - 小兵/野怪由 `createNpc` 创建且带能力域，故只有它们有 `AiBehaviorService MoveTar`。
      修复：`createHero` 传入 `battleContext`（一行），对齐类注释的 design D4
      「由本工厂在装配期注入战斗级依赖」与 `createNpc` 既有写法。
      排查期间逐项排除过的路径：上行链路 `AskMoveDir`(16387)/`AskMovePos`(16409) 已注册且全链路接线；
      `UserBaseInfo.guid` / `CreateBattle.guid` / `GOAppear.masterguid` 同源（均为 1）；
      `RobotAiSystem.tick`、`ensureRobotBehaviorTreeForHeroIfNeeded`、`GameObject.activate` 均正常；
      `RobotAICfg.xml` 三份 aiType 完整加载（609 条）、`RobotAIPathCfg` 197 条含 mapId 1001。
- [x] 3.2 运行实证：`python scripts/lastwar.py build` 后启动 `all-in-one`，
      注入 6 人 `CreateBattle`（`battleId=12345`），日志 SHALL 出现英雄移动记录且无 ERROR。
      实证：修复前英雄无 `Unit 11x started moving`；修复后
      `Unit 114/115/116/117/118 started moving (TARGET/TARGET+PATH), speed=720`，
      并出现英雄伤害效果（`Damage effect triggered: 114~118 ->`）；本局无相关 ERROR。
      真红：`BattleUnitFactoryHeroContextTest` 两个用例在移除 `battleContext` 后均 FAIL。
- [x] 3.3 定向测试、真红、`check_all.py` 12 步、全量 `mvn test`（1770 例 0 失败），
      本地 commit（不 push）。

## 4. 收尾与归档

- [x] 4.1 全量 `mvn test`（8 模块 1770 例 0 失败）、`python scripts/ci/check_all.py` 12 步全绿、
      `openspec validate --changes --specs` 全绿；据实补记 design 实施复核、勾齐 tasks。
- [x] 4.2 派 `doc-syncer`（token `ss`）回写 #1 / #2 / #3 的 C++ 语义结论
      （新增 2 篇 details、补对照表 §35 与索引），提交文档（commit `dff35c96`）。
- [x] 4.3 `openspec archive fix-battle-hero-phase-and-movement -y` 同步主 spec，
      回填主 spec Purpose，归档产物本地 commit（不 push）。

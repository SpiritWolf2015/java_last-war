# Tasks（对齐建筑 AI 开火节流与释放距离边界）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 考古 C++ `SSGameUnit.cpp:99-100/1197-1216`、`SSSkill.cpp:232/240/277/306`、`SSGUParameterMgr.cpp:68`、`SSGameObject.h:125`、`SkillCfg_manager.xml:950-984`，与 Java `SkillManager` / `Skill.canCast` / `AiBehaviorService` / `UnitConfigManager` 对照。
- [x] 0.2 实证 `toWorldRadius` 除以 100 导致不能直接复用 `getCollisionRadius`。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `UnitConfig` 增 `rawCollisionRadius`，`UnitConfigManager.toNpcConfig` 赋原始值。
- [x] 1.2 `BattleAiFactory` 建筑配置从普攻技能 `cooldownTime` 设 `attackInterval`。
- [x] 1.3 `AiBehaviorService` 增 `isInAttackRange` 并接入 `selectTarget` / `executeCombat`。
- [x] 1.4 新增定向测试（CD 配置驱动、原始半径、BUILDING/非 BUILDING 边界、源码锁），**真红验证**后恢复重绿。

## 2. 验证与收尾

- [x] 2.1 定向测试、全量 `mvn test`、`python scripts/ci/check_all.py`、`check_docs.py`、`openspec validate --changes --specs`；据实补记 design、勾齐 tasks。
- [x] 2.2 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle` 后建筑 objGuid 仍能用 1150501/1150601 开火，且 gate 技能状态消息正常。
- [x] 2.3 按 `移植文档沉淀规则.md` 判定是否需要 `doc-syncer` 回写 ss 知识库（change 名以 `align-` 开头且 design 引用 C++ 原件行号，适用；已派 `doc-syncer` 按 token `ss` 回写 5 份文档，主 agent 复核）。
- [x] 2.4 `openspec archive align-battle-building-ai-parity -y` 同步主 spec、回填 Purpose，归档产物本地 commit（不 push）。

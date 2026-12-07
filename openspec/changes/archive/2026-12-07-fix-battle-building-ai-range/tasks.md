# Tasks（补齐建筑 AI 半径并锁定 SNPCCfg 配置链）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 考古 `SSAI_Building.cpp` / `SSNPC.cpp` / `MapObjCfg.xml` 14 条静态建筑
      与 Java `BattleMapNpcManager` / AI 装配链 / 状态同步落点。
- [x] 0.2 运行实证：静态建筑 AI objGuid 1..14 的 `normalAttack` 命中 0 次
      （同期 473 条 / 60 个单位）。
- [x] 0.3 抓 SNPCCfg 配置下发实证坐实 G2：21004 `skillList=[1150501,...]`、
      `guardDist=1450`、`attackDist=1450`；1150501 `normalAttack=true`；
      `Load NPCCfg ok=52`、`Load NewSkillCfg ok=268`；诊断代码已还原。
- [x] 0.4 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `BattleAiFactory.buildNpcConfig` 对 BUILDING 按 `UnitConfig` 覆盖
      `detectionRange` / `attackRange`，配置缺失回退默认。
- [x] 1.2 新增定向测试（建筑半径、非建筑不受影响、配置缺失回退、G2 配置链源码锁），
      **真红验证**后恢复重绿。

## 2. 验证与收尾

- [x] 2.1 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle` 后
      scene 日志 SHALL 出现建筑 objGuid 的 `normalAttack`，gate 日志 SHALL 出现技能状态消息。
- [x] 2.2 定向测试、全量 `mvn test`、`python scripts/ci/check_all.py`、`check_docs.py`、
      `openspec validate --changes --specs`；据实补记 design、勾齐 tasks。
- [x] 2.3 按 `移植文档沉淀规则.md` 判定需要 `doc-syncer` 回写 ss 知识库（token `ss`），已派并复核。
- [x] 2.4 `openspec archive fix-battle-building-ai-range -y` 同步主 spec、
      回填 Purpose，归档产物本地 commit（不 push）。

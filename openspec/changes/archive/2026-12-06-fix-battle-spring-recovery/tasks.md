# Tasks（补齐泉水范围生命/法力恢复）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 C++ `/ Unity / Java 交叉考古：`SSGameUnit.cpp:98/107-174`、
      `Vector3D.h:49-55`、`SSBTreeCon_HeroInSpring.cpp:13`、
      `BattleUnitCombatService:796-835/938-948`、`HeroUtils:23-29`、
      `BattleRecoveryAppUtils:55`、`GSToGC.proto:35-36`。
- [x] 0.2 运行日志实证：基础恢复 `restored 1 HP` 在跑，但 1 点/秒 + 5 秒延迟，
      无 C++ 的 20%/秒泉水加成。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `BattleSystemConsts` 新增 `SPRING_RECOVER_RADIUS` / `SPRING_RECOVER_RATIO`。
- [x] 1.2 `BattleUnitCombatService` 新增 `isHeroInSpring`，并在
      `recoverHealth` / `recoverMana` 接入泉水加成与 delay 绕过。
- [x] 1.3 新增定向测试（泉水内外速率、delay 绕过、bornPos 门禁、源码锁），
      **真红验证**后恢复重绿。

## 2. 验证与收尾

- [x] 2.1 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle` 后
      scene 日志 `restored` 不再恒为 1、gate 日志 `NotifyHPChange`(26) /
      `NotifyMPChange`(27) 在泉水内显著增长。
- [x] 2.2 定向测试、全量 `mvn test`、`python scripts/ci/check_all.py`、`check_docs.py`、
      `openspec validate --changes --specs`；据实补记 design、勾齐 tasks。
- [x] 2.3 按 `移植文档沉淀规则.md` 判定需要 `doc-syncer` 回写 ss 知识库（token `ss`），已派并复核。
- [x] 2.4 `openspec archive fix-battle-spring-recovery -y` 同步主 spec、
      回填 Purpose，归档产物本地 commit（不 push）。

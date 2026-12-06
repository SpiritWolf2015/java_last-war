# Tasks（对齐 C++ IfNotNeedSynSight）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 用户实证（同 exe 连 C++ 正常）推翻上一轮「客户端资源缺失」定性。
- [x] 0.2 C++ / 配置 / Unity 交叉验证：`SSNPC.cpp:478-509`、`SSNPC.h:50-54`、
      `SSGameUnit.cpp:991-1016`、`SSBattle_Scene.cpp:22-41`、`FBAll_Const.h:1103-1131`、
      `MapObjCfg.xml`（`ReplaceID`）、`NPCCfg.xml`（14 个 type 的 eNpcType=3）、
      `CGLCtrl_GameLogic_MsgHandler.cs:3124-3196` / `EntityManager.cs:195-210` /
      `GameObjectPool.cs:104-124`。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `UnitCfgConsts` 增 summon 子类常量；`NpcUtils` 增 `isNotNeedSynSight(NPC)`。
- [x] 1.2 `SightNotifyService` GOAppear 组包与 DisappearInfo 组包跳过抑制单位，
      保留 HPMP / HeroInfo / SummonLife / State / AltarIcon 快照；日志只打印实际下发单位。
- [x] 1.3 新增定向测试：抑制判定、GOAppear 不含建筑、快照仍下发、Disappear 不含建筑；
      **真红验证**：回退过滤后 SHALL FAIL。
- [x] 1.4 订正主 spec D4 与 ss 知识库（只增不改留档追加订正段落）。

## 2. 验证与收尾

- [x] 2.1 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle` 后
      `[SIGHT_APPEAR]` SHALL 不再出现 14 个建筑 `objTypeId`，且英雄/野怪 GOAppear 仍正常。
- [x] 2.2 定向测试、真红、全量 `mvn test`、`python scripts/ci/check_all.py`、
      `check_docs.py`、`openspec validate --changes --specs`；据实补记 design、勾齐 tasks。
- [x] 2.3 `openspec archive fix-battle-building-sight-sync -y` 同步主 spec、
      回填 Purpose，归档产物本地 commit（不 push）。

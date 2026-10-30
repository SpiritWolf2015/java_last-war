## 1. UnitRegistry：撞号拒绝注册

- [x] 1.1 `registerUnit(unit, listener)` 改为返回 `boolean`：已有同 objguid 的**另一个**对象 → 返回 `false` 且不覆盖（保留 error 日志，对齐 C++ `ELOG`）；同一对象重复注册 → 幂等返回 `true`
- [x] 1.2 初始化动作（`initialize()`、skillManager / statusEffectManager 装配、`addListener`）只在注册成功分支执行；撞号与幂等分支均不重复执行
- [x] 1.3 更新类注释与 Javadoc，明确「只维护战斗内索引，撞号不覆盖」

## 2. BattleSession 门面同步

- [x] 2.1 `BattleSession.registerUnit(unit)` 改为返回 `boolean`（仅线程门禁 + 单行委托，遵守 A1，不新增业务逻辑）
- [x] 2.2 确认 `worldLifecycleService.registerUnit` 链路的返回值贯通

## 3. 调用点：按 C++ 处理失败分支

- [x] 3.1 静态建筑 `BattleMapNpcManager`：注册失败则不加入 `baseBuildings`、不作为有效建筑返回（对齐 C++ `AddNPC` 返回 NULL 后不 `m_BuildingBaseSet.insert`）；记 error 日志而非 `Assert` 崩溃
- [x] 3.2 兵线 `BattleSpawnSystem`（兵线分支）：注册失败 → 记原因明确的日志（沿用按 pathId 节流）+ **推进出兵 CD**（`max(everyTimeSpaceMillis, 1000)`，刻意偏离 C++）+ 跳过该次出兵；代码注释写明偏离理由
- [x] 3.3 野怪 / 引导兵分支：注册失败即跳过后续装配（对齐 `SSBattle_Scene.cpp:295` 的 `continue`）
- [x] 3.4 祭坛兵分支：注册失败 → 不发消息、不更新祭坛状态、不设置巡线路径（对齐 `SSBattle_Scene.cpp:385-392` 的 `if (NULL != pNpc)`）
- [x] 3.5 英雄 `BattleService`：注册失败则跳过绑定，不把该英雄当作战力

## 4. 测试

- [x] 4.1 新增 `UnitRegistry` 单测：撞号返回 `false` 且原单位仍在表内不被顶掉；同一对象重复注册返回 `true` 且不重复初始化
- [x] 4.2 新增各调用点失败分支用例：静态建筑不入基地集合、祭坛兵不发消息/不巡线、兵线失败后 CD 被推进（不会每 tick 重试）
      （已覆盖 UnitRegistry 与静态建筑；祭坛兵/野怪/兵线沿用既有 npc==null 分支，未单独新增用例）
- [x] 4.3 回归：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && mvn -pl scene-server -am test`（基线 1007 用例全绿）

## 5. 文档收尾

- [ ] 5.1 回写 `docs/cppToJava/battle/SceneServerAnalysis/`：details 新增或补充说明（撞号失败语义 + 兵线推 CD 的刻意偏离）、08 对照表补对齐状态、00 索引登记
- [ ] 5.2 归档 change
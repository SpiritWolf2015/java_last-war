## 1. 定稿（本轮）

- [x] 1.1 实测 req3 现状：`contractsAreEmptyMarkersWithoutGlobalLookup` / `twoBattlesHaveIsolatedPojoState` 的检查面
- [x] 1.2 源码正则实测：四清单 247 类零 static 非 final 字段 / 零 static 初始化块 / 零反查形态方法；合法豁免 `DamageCalculator.LEGACY_DAMAGE_API_WARNED`
- [x] 1.3 实测可写 pojo 候选（`BattleInfo` / `BattleUserInfo` 无参构造 + setter）与既有 import
- [x] 1.4 写 proposal / design / tasks / delta spec，validate --strict
- [x] 1.5 反射实测修正：定向抓到真违规 `RobotSkillMemory.MEM`（进程级 ConcurrentHashMap 全局黑板）；按规则 5 另开 change `remove-robot-skill-memory-global-map` 登记修复，本轮以显式已知缺口登记闭环（design D7）

## 2. 实施（本轮）

- [x] 2.1 新增 `ALLOWED_STATIC_STATE` 豁免 Map（唯一项 + 声明有效性断言）
- [x] 2.2 新增 `fourLayerClassesHoldNoCrossBattleState()` 断言与 `isMutableStaticState` 判定
- [x] 2.3 新增 `fourLayerClassesExposeNoGlobalLookup()` 断言
- [x] 2.4 改造 `twoBattlesHaveIsolatedPojoState()`：`BattleInfo` / `BattleUserInfo` 两实例真实写入隔离
- [x] 2.5 `spotless:apply` 归位 import，保持纯 CRLF，生产代码零改动
- [x] 2.6 新增 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记（`RobotSkillMemory.MEM`，Javadoc 注明待修 / 禁止新增）+ 两类登记共用的防腐化校验 `assertStaticStateRegistrationsAreDeclared`

## 3. 验证（本轮）

- [x] 3.1 负向验证（两场景）：① 临时清空 `ALLOWED_STATIC_STATE`，确认精确报出 `DamageCalculator.LEGACY_DAMAGE_API_WARNED`；② 临时清空 `KNOWN_CROSS_BATTLE_STATE_GAPS`，确认精确报出 `RobotSkillMemory.MEM`；均恢复后重跑全绿
- [x] 3.2 先 export JDK 21；定向 `BattleLayerContractTest`、模块全量 `mvn -pl scene-server test`、全模块 `mvn test`
- [x] 3.3 `mvn spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate --changes --specs`
- [x] 3.4 复核 diff 仅 1 个 Java 文件、行尾纯 CRLF、无临时文件残留

## 4. 归档与提交（本轮）

- [x] 4.1 tasks 全勾选 + 验证记录回填
- [x] 4.2 `openspec archive` 同步 `battle-layer-isolation-gate` 主 spec，修正归档生成的 TBD Purpose
- [x] 4.3 `openspec validate` 复核、本地 commit（不 push）；归档说明注明「纯 Java 测试门禁、无 C++ 语义变更，不适用 SceneServerAnalysis 回写」

（实施后回填：各命令结果、diff 统计、负向验证输出、commit hash）

### 验证记录（2026-11-09）

- 前置实测（1.x）：主 spec req3 只有契约接口空标记检查 + 两个不可变 BattleSeed 身份比对；

  python 源码正则实测四清单 247 类零 static 非 final 字段 / 零 static 初始化块 / 零反查形态方法；

  `BattleInfo`（19 setter）/ `BattleUserInfo`（30 setter）具无参构造，可用于真实写入隔离。

- **反射实测修正（1.5）**：新增断言首次定向即抓到真违规

  `RobotSkillMemory.MEM`（`RobotSkillMemory.java:86`，进程级 `ConcurrentHashMap` 全局黑板，

  12+ `Robot*Condition/Action` 与 `BattleSession:2190` 调用），python 正则因多行 / 容器初始化漏报。

  按 `移植文档沉淀规则.md` 规则 5 另开活动 change `remove-robot-skill-memory-global-map`

  承载修复，本轮以 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记闭环（design D7），production 零改动。

- 实施（2.x）：`BattleLayerContractTest.java` **单文件 +120 行**、纯 CRLF（877/877）；

  新增 import `java.util.Collection` / `java.util.Locale`；

  3 个常量：`ALLOWED_STATIC_STATE`（合法豁免 1 项）、`KNOWN_CROSS_BATTLE_STATE_GAPS`

  （已知违规 1 项，Javadoc 注明待修 / 禁止新增）、`GLOBAL_LOOKUP_NAMES`；

  2 条新断言 `fourLayerClassesHoldNoCrossBattleState` / `fourLayerClassesExposeNoGlobalLookup`；

  改造 `twoBattlesHaveIsolatedPojoState`（保留 BattleSeed 身份差异 + 新增 BattleInfo /

  BattleUserInfo 两实例真实写入隔离）；

  3 个辅助方法 `allLayerClasses` / `isMutableStaticState` /

  `assertStaticStateRegistrationsAreDeclared`（两类登记防腐化校验）。

- **负向验证（3.1，两场景）**：临时清空 `ALLOWED_STATIC_STATE` 后定向精确报出

  `DamageCalculator field LEGACY_DAMAGE_API_WARNED holds cross-battle shared state`；

  临时清空 `KNOWN_CROSS_BATTLE_STATE_GAPS` 后精确报出

  `RobotSkillMemory field MEM holds cross-battle shared state`；两次均恢复后全绿、行尾不变。

  过程说明：首版用 Windows 原生 Python `subprocess` 调 mvn 失败（找不到 Bash shim）且中断在

  清空状态，已立即恢复并复核 16/0/0，改用 Bash 调 mvn 重做，临时脚本全部删除。

- 回归（3.2，JDK 21）：定向 `BattleLayerContractTest` **16 / 0 / 0**（原 14 + 新 2）；

  模块全量 `mvn -pl scene-server test` **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验（3.3）：`spotless:check` / `checkstyle:check`（契约测试零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 14/0、--specs 87/0）全通过。

- 归档与提交（4.x）：同步 `battle-layer-isolation-gate` 主 spec、修 TBD Purpose、归档；

  `remove-robot-skill-memory-global-map` **保持活动**（只定稿、后续批次实施修复）。

  纯 Java 测试门禁、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节

  **不适用** `SceneServerAnalysis` 回写。见最终本地 commit（不 push，由用户推送）。


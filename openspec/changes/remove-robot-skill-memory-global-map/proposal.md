## Why

P1-3 的 req3 隔离强化新增断言抓到 `RobotSkillMemory.MEM`（`RobotSkillMemory.java:86`）：一个 `private static final ConcurrentHashMap<Long, Memory>`，按 objGuid 存机器人行为树运行时黑板（准备技能 / 过滤结果 / 选择结果 / 买道具索引 / 开局等待），由 `of(heroObjGuid)` / `clear(heroObjGuid)` 读写，被 12+ 个 `Robot*Condition/Action` 与 `BattleSession:2190` 调用。这是进程级全局反查表 + 跨战斗共享运行态，违反主 spec `battle-layer-contract` 的 req3「各场战斗的类实例与状态 SHALL 保持隔离」，也违反项目「移植不得自造 C++ 没有的全局结构，按 C++ 构造注入 battle」红线。

按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 5「发现既往 change 记为完成但实际有缺口的，SHALL 另开 change 登记，不静默放过」，本 change 登记该缺口的修复方案；`enforce-battle-layer-isolation` 以 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记让新断言可闭环，但登记不等于合规。

## What Changes

- 定稿「把机器人行为树运行时状态从进程级静态 Map 改为战斗级实例状态」的修复方案：状态落点、注入方式、12+ 调用点改造、清理钩子、门禁登记移除与分批计划。
- 本轮**只定稿、不改 Java 代码、不归档**；change 保持活动，后续批次实施。

## Impact

- 后续实施预计触及 `RobotSkillMemory`、`BattleSession`、12+ 个 `Robot*Condition/Action`、以及 `BattleLayerContractTest` 的 `KNOWN_CROSS_BATTLE_STATE_GAPS` 登记移除。
- 纯 Java 架构重构，不改变客户端协议、数值与 C++ 对齐结论；若实施中涉及 C++ 语义核对，归档时按规则回写 `SceneServerAnalysis`。

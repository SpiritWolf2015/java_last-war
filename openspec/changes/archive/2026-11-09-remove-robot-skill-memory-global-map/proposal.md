## Why

P1-3 的 req3 隔离强化新增断言抓到 `RobotSkillMemory.MEM`（`RobotSkillMemory.java:86`）：一个 `private static final ConcurrentHashMap<Long, Memory>`，按 objGuid 存机器人行为树运行时黑板（准备技能 / 过滤结果 / 选择结果 / 买道具索引 / 开局等待），由 `of(heroObjGuid)` / `clear(heroObjGuid)` 读写，被 12+ 个 `Robot*Condition/Action` 与 `BattleSession:2190` 调用。这是进程级全局反查表 + 跨战斗共享运行态，违反主 spec `battle-layer-contract` 的 req3「各场战斗的类实例与状态 SHALL 保持隔离」，也违反项目「移植不得自造 C++ 没有的全局结构，按 C++ 构造注入 battle」红线。

按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 5「发现既往 change 记为完成但实际有缺口的，SHALL 另开 change 登记，不静默放过」，本 change 登记该缺口的修复方案；`enforce-battle-layer-isolation` 以 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记让新断言可闭环，但登记不等于合规。

## What Changes

- 把机器人行为树运行时状态从进程级静态 Map 改为战斗级实例状态：新建 `BattleRobotSkillMemoryAccess` 窄接口、`BattleSession` 持有实例、`RobotSkillMemory` 去 static、12 个节点经 `RobotBtUtil.memoryOf(unit)` 访问、清理钩子改走本场实例、移除门禁已知缺口登记。
- 定稿批曾计划分 4 批；因项目禁止静态兼容桥接、调用点必须整组切换，实施时一次改完并归档。

## Impact

- 触及 `RobotSkillMemory`、`BattleSession`、`BattleContextView`、12 个 `Robot*Condition/Action`、4 个节点测试、`BattleLayerContractTest`、`BattleContextViewContractTest` 与新建窄接口，共 22 个既有文件 + 1 个新文件。
- 纯 Java 架构重构，不改变客户端协议、数值与 C++ 对齐结论；归档说明注明「无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写」。

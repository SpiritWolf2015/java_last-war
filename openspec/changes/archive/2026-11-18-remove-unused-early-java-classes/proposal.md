## Why

`CODEBUDDY.md` 与 `.codebuddy/rules/Java代码格式规范.md` 的权威实现清单把
`common.message.MessageHandler`、`common.model.Position` 记为「必须保留」，依据是
2026-10-31 治理同名类时记录的「MessageHandlerScanner 8 处 FQN 活跃使用」与
「PositionTest 300 行测试」。2026-11-18 全库四维核查推翻了这两条现状描述：

- `common.message.MessageHandler`：全库仅剩 `VirtualThreadServerFramework.java:112` 一个
  `registerHandler(common.message.MessageHandler)` 重载引用，零 implements；
  `MessageHandlerScanner` 现只认 `SimpleMessageHandler`（`:60-61`），那 8 处 FQN 使用
  在后续重构中已消失，该重载是孤立死路径。C++ 侧用函数指针表
  （`cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr.h:20-26`），没有处理器接口类。
- `common.model.Position`：生产调用点为零（零 import / 零 FQN / 零同包生产引用）；
  唯一使用者是 `scene-server/src/test/java/.../common/model/PositionTest.java`（13 用例），
  因包名同为 `common.model` 属跨模块同包、不需要 import。C++ 侧无 `CPosition` /
  `GetDirection` / 英文方位字符串，真实战斗坐标走 `sceneserver.gameobject.base.Position`
  + `Vector3`。归档 `2026-10-31-resolve-duplicate-class-names/tasks.md:9` 也写明它
  「因 PositionTest 恢复，不删」。

两者都是 phase2 早期（commit `77aa9d8c`）Java 自造，之后只有格式/注释清理、无功能演进。
但 `openspec/specs/duplicate-class-name-governance/spec.md:76-80` 的
「语义不等价的同名类不得互相替换」Scenario 点名这两份 Position 并要求「两侧都保留」，
与当前代码事实矛盾，须先修订契约再删。

## What Changes

- 删除两个类、`VirtualThreadServerFramework` 的孤立泛型重载、以及仅服务于被删类的
  `PositionTest`；`common/message/` 与 `common/model/` 两个包随之删空。
- 修订 `duplicate-class-name-governance` spec：语义不等价不等于「无限期保留」，
  零生产调用且 C++ 无对应的一侧 SHALL 按死代码删除流程处理。
- 订正 `CODEBUDDY.md`、`Java代码格式规范.md`、`README.md` 里过时的权威清单描述与
  失效的 `-Dtest=PositionTest` 命令示例。
- 按 `.codebuddy/rules/移植文档沉淀规则.md` 把「C++ 侧无对应」的结论同步到
  `docs/cppToJava/servers/common/00-索引.md`。

## Impact

- 无运行时行为变化：两个类均无生产调用点，被删重载从未被调用。
- 场景服测试总数减少 13 例（`PositionTest`）；其余测试不受影响。
- 归档 change `2026-10-31-resolve-duplicate-class-names` 的文件**不改写**（历史记录保留原貌），
  只在新 change 与文档中交叉引用「以本轮实测为准」。

# Proposal

## Why

`pojo-anemia-gap-audit` 归档后，`BattleLayerContractTest` 仍保留 `D1_ALLOWED_METHODS`(14) 与
`VALUE_OBJECT_PRIMITIVES`(21) 共 35 项例外放行登记。实测逐方法模拟门禁 `hasBusinessFeature`：
其中 **34 项方法体本就不会命中业务特征判定**（无时间/随机源、无 synchronized、读方法不写自身字段、
无跨对象协作、控制流 < 6、非访问器名方法控制流 < 3），仅 `GameUnit.normalizePermille` 因 3 个 if 命中
`nonAccessorName`。这些冗余登记是 P1-5 `align-battle-pojo-anemia-exceptions` 时期「把现状写进 spec 当例外」
的遗留；`isRegisteredException` 会跳过登记方法，若这些方法将来变充血门禁反而检测不到。
按 `battle-pojo-anemia` req1 已收敛的「登记名单 SHALL 为经逐方法论证的最小集合」口径，本 change 把清单收敛到最小集合。

## What Changes

- `D1_ALLOWED_METHODS` 由 14 项收敛为 1 项（`GameUnit.normalizePermille`），移除 13 项冗余登记并同步注释。
- 删除整体冗余的 `VALUE_OBJECT_PRIMITIVES` 清单（21 项）、`valueObjectPrimitivesAreDeclaredAndNonRedundant`
  自洽性测试（清单已不存在）与 `isRegisteredException` 中对该清单的引用；核心门禁断言全部保留、**零放宽**。
- 35 项方法体与调用点全部保留（实测全部活跃、方法体合规，无死代码、无迁移），仅移除例外放行资格。
- 门禁负向验证：临时给已移除登记的方法加时间源，门禁 SHALL 报出未登记充血方法，实证敏感度提升。
- 同步 `battle-pojo-primitive-exceptions` 主 spec（补一条「登记项 SHALL 收敛为门禁命中的最小集合」requirement）。

## Capabilities

### New Capabilities

（无。复用既有 capability 路径。）

### Modified Capabilities

- `battle-pojo-primitive-exceptions`: 补充「例外登记项 SHALL 收敛为门禁命中的最小集合、冗余项 SHALL 移除」的
  requirement 与验收场景；既有 requirement 与 scenario 判定结论不变。

## Impact

- **代码**：仅 `scene-server/src/test/.../battle/layer/BattleLayerContractTest.java`（门禁清单与自洽性测试），
  不改动任何生产 Java 代码。
- **spec**：`battle-pojo-primitive-exceptions` 主 spec 新增 1 个 requirement；`battle-pojo-anemia` req1
  的「最小集合」表述本就吻合，不改。
- **架构原则 / 项目约束**：不触及 A1-A9 红线（不改线程模型、单例、Nacos、路由、GUID、线格式、外部源）；
  属门禁自洽性收敛，与 A6（pojo 贫血化正确性）间接相关。无原则偏离。
- **行为影响**：生产代码零改动；门禁对 34 个方法的监控能力由「跳过」变为「按方法体特征扫描」，更严格。

# Design

## Context

动机与实测数据见 `proposal.md` § Why。当前状态：

- `BattleLayerContractTest` 的 `D1_ALLOWED_METHODS`(14) + `VALUE_OBJECT_PRIMITIVES`(21) 共 35 项例外登记，
  `KNOWN_POJO_BUSINESS_METHODS` 已在批 7 归零。
- 全库逐方法实测（模拟 `hasBusinessFeature`）：34 项不会命中业务特征、1 项（`GameUnit.normalizePermille`）命中
  `nonAccessorName`；35 项全部活跃（含同类内部 helper 调用），方法体全部合规，无死代码。
- 门禁对两个清单各有 `assertFalse(isEmpty())` 自洽性断言；`isRegisteredException` 同时查两个清单。
- `battle-pojo-anemia` req1 已收敛为「登记名单 SHALL 为经逐方法论证的最小集合」；`battle-pojo-primitive-exceptions`
  spec 约束登记不放宽。

## Goals / Non-Goals

**Goals:** 把例外放行清单收敛为门禁命中的最小集合；提升门禁对 34 个方法的敏感度；同步 spec 表述；零放宽核心断言。

**Non-Goals:** 不改任何生产 Java 代码、不删除/迁移 35 个方法、不新增登记项、不改 `KNOWN_POJO_BUSINESS_METHODS`、
不改 `battle-pojo-anemia` req1、不处理其它开放项（构造器时间源 / 四层契约覆盖 / docs 类名残留）。

## Decisions

### D1 · 只保留 1 项真需要登记的方法

`D1_ALLOWED_METHODS` 收敛为 `Map.of(GameUnit.class, Set.of("normalizePermille"))`：该方法 3 个 if 命中
`nonAccessorName`（非访问器前缀 + control>=3），若移除登记会被 `pojoClassesHaveNoBusinessMethods` 报未登记。

- 备选「把 3 个 if 压到 <3 以彻底清空清单」：否决，属为凑清单而改生产代码，超出收敛范围。
- 备选「保留 34 项并补论证」：用户已选「一次收敛到最小集合」，不采用。

### D2 · 删除 VALUE_OBJECT_PRIMITIVES 清单与对应自洽性测试

21 项全部冗余，清空后 `assertFalse(VALUE_OBJECT_PRIMITIVES.isEmpty())` 无对象可校验。决策：删除常量、
删除 `valueObjectPrimitivesAreDeclaredAndNonRedundant` 测试、从 `isRegisteredException` 移除该分支。

- 备选「保留空 Map 并把断言改成允许为空」：否决，空清单 + 空测试是死结构，且会让门禁 @Test 数虚高。
- 核心断言（`pojoClassesHaveNoBusinessMethods`、`everyTouchedClassDeclaresExactlyOneLayer` 等）全部保留，
  `d1AllowedMethodsAreDeclaredAndNonRedundant` 仍校验保留的 1 项；**未放宽任何业务判定断言**，删除的仅是
  「对已不存在的清单做自洽性检查」的测试。
- 注释口径同步（规则 29）：`D1_ALLOWED_METHODS` 的 Javadoc 改为说明「仅保留被门禁命中的最小集合」，
  删除 `VALUE_OBJECT_PRIMITIVES` 的 Javadoc 与 `isRegisteredException` 的相关注释。

### D3 · 门禁负向验证（敏感度提升实证）

临时给一个已移除登记的方法（如 `Vector3.add`）加入 `System.currentTimeMillis();`，跑
`BattleLayerContractTest` 定向：SHALL 失败并精确报出未登记的 `[Vector3.add]`；恢复后基线绿。
这证明移除冗余登记后门禁不再跳过这些方法，是**收紧**而非放宽。

### D4 · spec 同步

`battle-pojo-primitive-exceptions` 主 spec 补一条 requirement（登记项 SHALL 收敛为门禁命中的最小集合 +
3 个 scenario）；`battle-pojo-anemia` req1 的既有「最小集合」表述吻合，不改。落地见 delta spec。

## Risks / Trade-offs

- [删除 `valueObjectPrimitivesAreDeclaredAndNonRedundant` 被误读为放宽门禁] → D2 说明其为「清单自洽性」测试，
  清单删除后无对象；D3 负向验证实证门禁更严。
- [34 个方法将来变充血] → 移除登记后门禁按方法体特征扫描，会拦下；正是收敛目的。
- [`normalizePermille` 仍登记] → 方法体命中 `nonAccessorName`，属最小集合中的必要项；若将来重写方法体降控制流，
  可再移除登记（留后续）。

## Migration Plan

1. 门禁清单收敛（D1 / D2）与注释同步。
2. delta spec 与主 spec 同步（D4）。
3. 负向验证（D3）+ 三级回归 + 静态校验。
4. tasks 全勾选、单独本地 commit（不 push）；归档留后续（用户触发）。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | N/A：只改门禁清单，不涉及生产类职责。 |
| 2 | OCP | N/A：不新增扩展点。 |
| 3 | LSP | N/A：无继承变化。 |
| 4 | DIP | N/A：无依赖变化。 |
| 5 | ISP | N/A：无接口变化。 |
| 6 | LoD | N/A：无跨层访问变化。 |
| 7 | CARP | N/A。 |
| 8 | A1 `BattleSession` | N/A：不触碰。 |
| 9 | A2 单例 | N/A：不新增。 |
| 10 | A3 异步 | N/A：不引入。 |
| 11 | A4 Nacos | N/A：不涉及服务发现。 |
| 12 | A5 路由 | N/A。 |
| 13 | A6 完整复刻 C++ 语义 | 间接相关：门禁按方法体特征验收 pojo 贫血化，收敛后敏感度提升；不改 C++ 语义。 |
| 14 | A7 GUID | N/A。 |
| 15 | A8 线格式 | N/A：不触及。 |
| 16 | A9 外部源码只读 | N/A：本 change 不读取外部源。 |

**无原则偏离**；A4 / A5 / A9 绝对红线均不放宽。生产代码零改动，不新增类，不触碰 `BattleSession`。

## 实施记录（2026-11-11）

### 2.1 / 2.2 门禁清单收敛

- `D1_ALLOWED_METHODS` 14 项 → 1 项（`GameUnit.normalizePermille`），删除 Hero / BattleInfo 条目与 GameUnit 其余 12 项；Javadoc 改为「仅保留被门禁命中的最小集合」（规则 29），登记 34 项冗余移除原因。
- 删除 `VALUE_OBJECT_PRIMITIVES` 常量（21 项）与 Javadoc、`valueObjectPrimitivesAreDeclaredAndNonRedundant` 测试（清单自洽性检查，清单已不存在）、`isRegisteredException` 中对该清单的分支；清理 8 个随之未使用的 import（`AttributeModifier` / `AttributeValue` / `Position` / `Vector3` / `Hero` / `InventoryItem` / `PassiveSkillConfig` / `PassiveEffectConfig`）；`BattleInfo` 因 BattleSeed 测试仍使用，import 保留。
- 核心断言全部保留：`pojoClassesHaveNoBusinessMethods`、`everyTouchedClassDeclaresExactlyOneLayer`、`d1AllowedMethodsAreDeclaredAndNonRedundant`（仍校验保留的 1 项）等；门禁 @Test 15 → 14，仅删「对已不存在的清单做自洽性检查」的测试，**未放宽任何业务判定断言**。
- 验证：D6 `mvn -pl scene-server -am clean test-compile` BUILD SUCCESS；`BattleLayerContractTest` 定向全绿（改动后门禁 `detected` 仍为空，双向核对绿）。

### 2.3 负向验证（敏感度提升实证）

临时给已移除登记的 `Vector3.add` 方法体加 `System.currentTimeMillis();` → 定向 SHALL 失败并精确报出未登记的 `[Vector3.add]`；恢复 `Vector3.java` 后基线绿。证明移除冗余登记后门禁不再跳过这 34 个方法，是**收紧**而非放宽。

### 3.1 / 3.2 spec 同步核对

`battle-pojo-anemia` req1 的「登记名单 SHALL 为经逐方法论证的最小集合，SHALL NOT 用于放行跨对象协作 / 触达时间或随机源 / 重控制流或状态机业务方法，SHALL NOT 新增未论证项」与收敛结果吻合，不改主 spec；delta spec 的 ADDED requirement（首行含 SHALL、正文单行）`openspec validate converge-pojo-exception-allowlist --strict` valid。

## 阶段 4 回归记录（2026-11-11）

- 三级回归：D6 BUILD SUCCESS；模块全量 **1093 / 0 / 0 / 0**（1094 − 1 个删除的清单自洽性测试）；全模块 `mvn test` BUILD SUCCESS。
- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate --strict` 全通过；`--changes --specs` 109 passed / 1 failed（既有历史 change）。
- 改动面：仅 `BattleLayerContractTest.java` 与 4 个 change artifacts；生产 Java 零改动；门禁 Java 纯 CRLF、artifacts 纯 LF。
- 负向验证（2.3）已在实施记录登记：移除冗余登记后门禁可拦下 `Vector3.add` 回退为充血形态。

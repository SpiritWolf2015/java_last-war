## Context

P1-5 把两份 pojo 放行清单（合计 43 项 / 10 类）的例外口径定稿进主 spec `battle-pojo-anemia` 后，剩下的是「清单收敛试点」：把真正可以移除的登记项清掉。本轮按实测选**最小且零行为风险**的一块——删除 3 个全库零调用点的死方法。

### 实测：43 项的形态与调用点

| 类别 | 约数 | 代表 | 本轮处置 |
|---|---|---|---|
| 纯值计算 / 只读值查询 | 24 | `Vector3.dot` / `clampPermille` / `normalizePermille` | 保留（spec 本就允许） |
| 状态刷新 / 容器增删 / 事件通知 | 17 | `notifyXxx`（25+ 生产调用）、`updateShieldState`（4）、`addModificationValue`（4） | 保留（活跃调用点，迁出改动面大） |
| 对象复制 | 2 | `clone` | 保留 |

**三个死方法（全库零调用点）**：

| 方法 | 全库出现 | 生产调用 | 测试调用 | 反射/字符串 |
|---|---|---|---|---|
| `InventoryItem.addQuantity` | 定义 + 登记 2 处 | 0 | 0 | 0 |
| `InventoryItem.reduceQuantity` | 定义 + 登记 2 处 | 0 | 0 | 0 |
| `AttributeValue.resetModification` | 定义 + 注释 + 登记 3 处 | 0 | 0 | 0 |

Grep 范围为全仓库所有模块的 `.java`（排除 `target/`），含方法名字符串匹配，确认无 `obj.addQuantity(...)` / `::addQuantity` / 反射 `"addQuantity"` 等任何形式的调用。三个方法都无 C++ 行号 Javadoc，是 Java 侧 D13 批次顺手登记的状态刷新原语，不是 C++ 移植产物；`InventoryItem` 已有 `setQuantity(int)` 访问器，`AttributeValue` 的 `addModificationValue` / `addPercentModification` / `clone` 均活跃，删除不影响任何能力。

### 不作为本轮范围的三项（实测理由）

- `PassiveSkillConfig.addPassiveEffect`：生产零调用但 **5 处测试**在用（`PassiveSkillSystemTest` 4 + `BattlePassiveTickSystemTickTest` 1），属活跃 API；删除要改测试，留后续。
- `Vector3.normalize(void)`：11 处 `.normalize()` 里 3 处是 DOM `Document.normalize()` / `java.nio.file.Path.normalize()` 干扰；真 `Vector3.normalize()` 8 处，且 `normalized()`（:113）内部依赖它的原地语义。改成返回新对象会与 `normalized()` 重复并需重构 8 处调用，收益低风险中。
- 8 个 `GameUnit.notifyXxx` / `addListener` / `updateShieldState` / `addBattleUser`：有 25+ 处生产调用（集中在 `BattleUnitCombatService` / `BattleUnitMovementService` / `UnitRegistry`），迁到 service 是结构性重构，改动面大。

## Decisions

### D1 · 删除而非迁移 / 改写

零调用点方法 SHALL 直接删除（项目「禁止照抄无调用点死代码」口径），不迁到 service、不改写成返回新对象——两者都会给死代码续命。删除后 `VALUE_OBJECT_PRIMITIVES` 里 `InventoryItem` 剩 `clone`、`AttributeValue` 剩 `addModificationValue` / `addPercentModification` / `clone`，均活跃且有声明。

### D2 · 登记与注释同步

从 `VALUE_OBJECT_PRIMITIVES` 移除 `"addQuantity", "reduceQuantity"` 与 `"resetModification"` 三项；按规则 29 同步修正 2 处注释（`InventoryItem` 的「状态刷新原语」注释整行删除，`AttributeValue` 注释去掉「resetModification 清零自身修正值；」前缀）。`valueObjectPrimitivesAreDeclaredAndNonRedundant` 的「登记项确有声明」校验会在漏改时报错，形成双向约束。

### D3 · 门禁条数与覆盖面不变

不删任何断言、不放宽任何检查；`pojoClassesHaveNoBusinessMethods`（扫描驱动后遍历 `layerClasses(InBattlePojo.class)`）与两条登记校验断言继续全绿。删除方法后 `InventoryItem` / `AttributeValue` 的剩余方法全是访问器前缀或仍登记的原语，断言自然通过。

### D4 · 零语义变更，不建 MODIFIED delta

按 `fix-battle-spec-purpose-sections` 先例，主 spec requirement 无新增 / 修改 / 删除，不建 `## MODIFIED Requirements`；delta spec 用新 capability `battle-pojo-primitive-liveness` 承载一条可校验约束（不编码类名，符合 `config.yaml` specs 规则）。

### D5 · 行尾与编码

3 个目标文件实测纯 CRLF（113/113、147/147、550/550），删除块按 CRLF 精确匹配；新建 change artifacts 纯 LF / UTF-8 无 BOM。改完 `git diff --check`、`spotless:check` 兜底。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP / OCP | 只删死方法，不动职责与依赖 |
| A1-A9 | 不改线程模型、不引入全局结构、不改层次契约、不放宽既有断言、不新增依赖 |
| A6 / 死代码红线 | 删除零调用点代码，不迁移、不续命 |
| 规则 29 | 改代码同步改注释与登记 |

## Risks / Trade-offs

- 三个方法理论上可能被仓库外的动态调用（反射字符串）使用，但全库 Grep 已覆盖方法名字符串、且是 `public` 实例方法而非 SPI；若有外部依赖会在编译期暴露，风险可忽略。
- 本轮只收敛 3 项（43 → 40），其余 40 项按实测留后续；design 已给出逐项不做的理由，不静默放过。

## Non-Goals

不改任何活跃方法的签名 / 实现、不迁出 `notifyXxx` 等事件通知原语、不改写 `Vector3.normalize`、不动 `PassiveSkillConfig.addPassiveEffect` 与 5 处测试、不改 4 个独立登记 Map 的其它项、不改任何主 spec requirement 文本、不做 P1-4 之后的其它候选。

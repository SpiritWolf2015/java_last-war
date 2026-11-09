## Why

P1-4 的 `enforce-battle-layer-scan-gate` 用「静态清单 + 全库扫描一致性」把四层声明门禁补强，但四张手写清单（247 项）与约 247 行 import 仍需随新增类手工维护；该 change 的 design 明确把「扫描驱动重构」登记为独立后续方向，本轮兑现。

反射探针实测：`scene-server` 包下 651 个顶层类中，`public && !isInterface && 实现任一层次契约` 的类恰为 **247 个**，与四清单 247 项**双向差集 0 / 0**；清单 247 项全部实现契约。边界只有 2 个 package-private 类（既有 D16 豁免）与 5 个接口（按 `isInterface()` 排除）。因此扫描口径可完全等价替代手写清单，D18 的 51 个永久排除（未实现契约的类）本就不在扫描结果里，无需复杂排除表。

## What Changes

- 删 `CONTROLLER_CLASSES` / `SERVICE_CLASSES` / `DAO_CLASSES` / `POJO_CLASSES` 四个清单定义，`spotless:apply` 自动清掉失效 import。
- 新增 `LAYER_CLASSES`（一次扫描按 4 个契约分组）与 `layerClasses(contract)`；约 10 处断言改用扫描结果、`allLayerClasses()` 改遍历扫描结果。
- 删 `everyContractImplementorIsRegistered`（手写清单一致性断言失去前提，语义由「扫描即分类」天然保证；`everyTouchedClassDeclaresExactlyOneLayer` 改为对扫描结果，继续保证唯一层次）。
- 新增 capability `battle-layer-scan-driven-gate` 固化「分层由扫描生成、新增类无需登记」的约束。零语义变更，不建 MODIFIED delta。

## Impact

- 仅 `BattleLayerContractTest.java` 一个 Java 文件（876 行 → 约 550 行）+ openspec change；production 行为零改动。
- 门禁断言 16 → 15（移除的是冗余的一致性检查，其余断言等价覆盖）；四层分类结果与重构前完全一致（探针复核 25/171/6/45）。
- 归档后新增主 spec `battle-layer-scan-driven-gate`；纯测试重构、无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写。

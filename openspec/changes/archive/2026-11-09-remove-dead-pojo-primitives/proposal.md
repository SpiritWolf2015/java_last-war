## Why

P1-5 定稿「pojo 原语例外口径」后，43 项放行清单仍含 3 个**全库零调用点**的死方法：`InventoryItem.addQuantity` / `reduceQuantity`、`AttributeValue.resetModification`。全量 Grep（所有模块、含测试与反射字符串）确认这 3 个方法只有定义与门禁登记、无任何调用；它们是纯 Java 值对象辅助（无 C++ 行号引用），类里也都有等效访问器（`setQuantity`）或其它修正值方法。按「禁止照抄无调用点死代码」的既有口径，应删除而非继续登记放行。

本轮做 P1-5 的「清单收敛试点」：删 3 个死方法 + 同步移除 3 项登记，`VALUE_OBJECT_PRIMITIVES` 24 → 21、总数 43 → 40；登记腐化断言（`valueObjectPrimitivesAreDeclaredAndNonRedundant`）会强制登记与方法声明一致，形成双向约束。

## What Changes

- 删 `InventoryItem.addQuantity` / `reduceQuantity`、`AttributeValue.resetModification` 三个方法及 Javadoc；修正 `VALUE_OBJECT_PRIMITIVES` 里 2 处对应注释。
- 新增 capability `battle-pojo-primitive-liveness`，用 ADDED requirement 固化「放行登记项 SHALL 在目标类确有声明且 SHALL NOT 为全库零调用点」。
- 零语义变更按 `fix-battle-spec-purpose-sections` 先例不建 MODIFIED delta。

## Impact

- 3 个 Java 文件（2 个生产 pojo + 1 个契约测试）的纯删除 / 登记移除；production 行为零变化（死代码）、测试零改动。
- 归档后新增主 spec `battle-pojo-primitive-liveness`；`Vector3.normalize` 改写、事件通知原语迁出、`PassiveSkillConfig.addPassiveEffect`（仅测试用）按实测留后续，不在本轮扩大范围。
- 纯 Java 死代码清理、无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写。

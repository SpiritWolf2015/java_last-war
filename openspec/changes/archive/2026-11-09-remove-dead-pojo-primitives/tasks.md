## 1. 定稿（本轮）

- [x] 1.1 实测 43 项清单按形态归类（纯值计算 24 / 状态变更类 17 / 对象复制 2）与各项调用点
- [x] 1.2 全库 Grep（所有模块，含测试与反射字符串）确认 3 个死方法零调用点
- [x] 1.3 实测 `Vector3.normalize` 的 3 处同名干扰与 `normalized()` 内部依赖、`addPassiveEffect` 5 处测试调用、事件通知原语 25+ 生产调用，定「不做」边界
- [x] 1.4 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（本轮）

- [x] 2.1 删 `InventoryItem.addQuantity` / `reduceQuantity` 两个方法
- [x] 2.2 删 `AttributeValue.resetModification` 方法及其 Javadoc
- [x] 2.3 从 `VALUE_OBJECT_PRIMITIVES` 移除 3 项登记并同步修正 2 处注释
- [x] 2.4 `spotless:apply` 归位，复核 3 个文件仍纯 CRLF

## 3. 验证（本轮）

- [x] 3.1 先 export JDK 21；D6 `mvn -pl scene-server -am clean test-compile`
- [x] 3.2 定向 `BattleLayerContractTest` 及相关 goods/attribute 测试、模块全量、全模块 `mvn test`
- [x] 3.3 `mvn spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate --changes --specs`
- [x] 3.4 复核 3 个方法名全库归零、`VALUE_OBJECT_PRIMITIVES` 24→21（总数 43→40）、门禁断言仍全绿、无临时文件残留

## 4. 归档与提交（本轮）

- [x] 4.1 tasks 全勾选 + 验证记录回填
- [x] 4.2 `openspec archive` 同步 `battle-pojo-primitive-liveness` 主 spec，修正归档生成的 TBD Purpose
- [x] 4.3 `openspec validate` 复核、本地 commit（不 push）；归档说明注明「纯 Java 死代码清理、无 C++ 语义变更，不适用 SceneServerAnalysis 回写」

（实施后回填：各命令结果、diff 统计、残留复核、commit hash）

### 验证记录（2026-11-09）

- 前置实测（1.x）：43 项清单（D1 19 / VALUE_OBJECT_PRIMITIVES 24）按形态归类；

  全库 Grep（所有模块，含测试与反射字符串）确认 `InventoryItem.addQuantity` /

  `reduceQuantity`、`AttributeValue.resetModification` 三个方法**零调用点**（只有定义 + 登记）；

  `Vector3.normalize` 11 处里 3 处是 DOM / Path 同名干扰、8 处真调用且 `normalized()` 内部依赖，

  `addPassiveEffect` 5 处测试调用、事件通知原语 25+ 生产调用 —— 均定为本轮不做（design 已逐项论证）。

- 实施（2.x）：**3 文件 / 2 增 20 删**，纯 CRLF（105/105、139/139、548/548）：

  删 `InventoryItem.addQuantity` / `reduceQuantity`、`AttributeValue.resetModification` 及 Javadoc；

  从 `VALUE_OBJECT_PRIMITIVES` 移除 3 项登记并同步修正 2 处注释（规则 29）；

  `D1_ALLOWED_METHODS` 19 项不变，`VALUE_OBJECT_PRIMITIVES` **24 → 21**，总数 **43 → 40**。

  `valueObjectPrimitivesAreDeclaredAndNonRedundant` 继续校验剩余登记项确有声明，双向约束自洽。

- 验证（3.x，JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向 `BattleLayerContractTest` **15 / 0 / 0**；模块全量 `mvn -pl scene-server test`

  **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（3 个改动文件零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 93/0）全通过；

  `addQuantity` / `reduceQuantity` / `resetModification` 全库 `.java` **残留归零**、无临时文件残留。

- 归档与提交（4.x）：同步 `battle-pojo-primitive-liveness` 主 spec、修 TBD Purpose、归档；

  见最终本地 commit（不 push，由用户推送）。

  **归档说明**：纯 Java 死代码清理、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`

  第 4 节**不适用** `SceneServerAnalysis` 回写。剩余 40 项登记按 design 边界保留，不静默放过。


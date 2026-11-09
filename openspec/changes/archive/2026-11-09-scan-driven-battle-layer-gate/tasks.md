## 1. 定稿（本轮）

- [x] 1.1 实测四清单 247 项（25/171/6/45）、276 行 import、15+ 处消费点
- [x] 1.2 临时反射探针：`public && !isInterface && 实现契约` = 247，双向差集 0/0，清单全部实现契约
- [x] 1.3 核实 D18 51 个永久排除均为未实现契约的类、无需排除表
- [x] 1.4 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（本轮）

- [x] 2.1 改类 Javadoc（扫描自动分层，不再手工登记）
- [x] 2.2 删 4 个清单定义；新增 `LAYER_CLASSES` / `initLayerClasses()` / `layerClasses(contract)` 与 `LinkedHashMap` import
- [x] 2.3 删 `everyContractImplementorIsRegistered`；`everyTouchedClassDeclaresExactlyOneLayer` 与 `allLayerClasses()` 改用扫描结果
- [x] 2.4 约 10 处断言消费点改用 `layerClasses(对应契约)`；`upperLayersDoNotBypassServiceBoundary` 的硬编码部分保留
- [x] 2.5 `spotless:apply` 自动清理失效 import，保持纯 CRLF

## 3. 验证（本轮）

- [x] 3.1 先 export JDK 21；D6 `mvn -pl scene-server -am clean test-compile`
- [x] 3.2 第二次临时探针：`LAYER_CLASSES` 四层 SHALL 为 25/171/6/45、合计 247，跑完即删
- [x] 3.3 定向 `BattleLayerContractTest`、模块全量、全模块 `mvn test`
- [x] 3.4 `mvn spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate --changes --specs`
- [x] 3.5 复核四清单常量名与 import 残留归零、diff 仅 1 个 Java 文件、行尾纯 CRLF、无临时文件残留

## 4. 归档与提交（本轮）

- [x] 4.1 tasks 全勾选 + 验证记录回填（含探针两次结果与门禁 16→15 说明）
- [x] 4.2 `openspec archive` 同步 `battle-layer-scan-driven-gate` 主 spec，修正归档生成的 TBD Purpose
- [x] 4.3 `openspec validate` 复核、本地 commit（不 push）；归档说明注明「纯测试重构、无 C++ 语义变更，不适用 SceneServerAnalysis 回写」

（实施后回填：各命令结果、探针输出、diff 统计、commit hash）

### 验证记录（2026-11-09）

- 前置实测（1.x）：四清单 247 项（25/171/6/45）、276 行 import、15+ 处消费点；

  第一次反射探针：扫描 651 个顶层类（unloadable 0），

  `public && !isInterface && 实现任一契约` = **247**，与四清单双向差集 **0 / 0**，

  清单 247 项全部实现契约；边界 = 2 个 package-private（既有 D16 豁免）+ 5 个接口。

  D18 的 51 个永久排除均为未实现契约的类，不在扫描结果里，无需排除表。

- 实施（2.x）：`BattleLayerContractTest.java` **单文件 876 → 550 行**、import **276 → 51**、

  **48 增 / 374 删**、纯 CRLF（550/550）。删 4 个清单定义与 `everyContractImplementorIsRegistered`；

  新增 `LAYER_CLASSES` / `initLayerClasses()` / `layerClasses(contract)`（一次扫描按 4 契约分组，

  扫描口径与 P1-4 断言逐字一致）；10 处断言改用 `layerClasses(...)`、`allLayerClasses()` 遍历扫描结果；

  `everyTouchedClassDeclaresExactlyOneLayer` 改对扫描结果；类 Javadoc 与 @DisplayName 同步；

  `spotless:apply` 自动清掉 225 行失效 import。4 个独立登记 Map / CONTRACTS / 辅助断言零改动。

- 验证（3.x，JDK 21）：

  D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  **第二次探针**：`LAYER_CLASSES` 四层 = **25 / 171 / 6 / 45、合计 247**，与原清单逐层完全一致，

  探针跑完即删；

  定向 `BattleLayerContractTest` **15 / 0 / 0**（门禁 16 → 15，移除的是恒真的一致性断言，

  语义由「扫描即分类」天然保证，design D3 已论证）；

  模块全量 `mvn -pl scene-server test` **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（契约测试零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 92/0）全通过；

  四清单常量名归零、无探针 / 临时文件残留、Java 文件纯 CRLF。

- **过程修正**：首次 D6 因临时探针文件是 LF（spotless 要求 CRLF）被 `spotless:check` 拦下，

  给 D6 / 探针加 `-Dspotless.check.skip=true` 重跑通过；探针删除后三级回归不带 skip 正常全绿。

- 归档与提交（4.x）：同步 `battle-layer-scan-driven-gate` 主 spec、修 TBD Purpose、归档；

  见最终本地 commit（不 push，由用户推送）。

  **归档说明**：纯测试重构、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`

  第 4 节**不适用** `SceneServerAnalysis` 回写。


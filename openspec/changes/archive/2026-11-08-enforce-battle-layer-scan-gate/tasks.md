## 1. 建立 artifacts

- [x] 1.1 `openspec/changes/enforce-battle-layer-scan-gate/` 下建 `proposal.md`、`design.md`、
      `tasks.md`、`specs/battle-layer-scan-gate/spec.md`（delta 用 `## ADDED Requirements`，
      零语义变更不建 MODIFIED，依据 `fix-battle-spec-purpose-sections` D1）
- [x] 1.2 proposal 写明 Why / What / Capabilities / Impact（含 A1-A9 与不适用 SceneServerAnalysis 回写）
- [x] 1.3 design 写明 D1-D5、漏网实测表、扫描边界、豁免口径、Architecture Principles Compliance 16 项

## 2. 前置实测（已完成，作为实施依据）

- [x] 2.1 四清单实测：`CONTROLLER_CLASSES` 25 / `SERVICE_CLASSES` 164 / `DAO_CLASSES` 6 /
      `POJO_CLASSES` 44，合计 239 项；清单中在源码找不到同名文件 0 个（无失效项）
- [x] 2.2 全库实测：`sceneserver` 下 374 个顶层类型；显式 `implements InBattle*` 156 个在清单 +
      **1 个不在清单**（`BattleUnitMovementService`）；一级继承另有 2 个未登记
      （`RobotAlwaysCondition` / `RobotHasLockedTargetCondition`，均 package-private）
- [x] 2.3 误报核实：`BattleSession` / `SightContext` 不含 `InBattle*`；全库仅
      `BattleMessageHandler extends InBattleController` 一个接口 extends 契约，按 D2 排除接口即可
- [x] 2.4 手段与行尾：纯 JDK 目录遍历不引依赖；测试文件纯 CRLF（673/673）、新建 change 文档纯 LF

## 3. 实施（唯一代码改动：`BattleLayerContractTest.java`）

- [x] 3.1 `SERVICE_CLASSES` 增 `BattleUnitMovementService.class` + 1 条 import
      （`battle.move` 包，ASCII 升序插入）
- [x] 3.2 新增 `scanSceneServerClasses()` 私有静态方法：纯 JDK 遍历
      `ClassLoader.getResources("com/gzc/just/play/last/war/sceneserver")` 下 `.class`，
      跳过 `$` 内部类、`Class.forName(name, false, loader)` 加载；非 `file:` 根与加载失败计入
      `unloadable` 并断言为空，SHALL NOT 静默跳过
- [x] 3.3 新增 1 条断言 `everyContractImplementorIsRegistered()`：扫描结果排除 `isInterface()` /
      非 public 类后，凡 `CONTRACTS` 中任一契约 `isAssignableFrom(cls)` 的类 SHALL 在四清单并集中，
      失败时列出全部未登记类的全限定名
- [x] 3.4 `mvn spotless:apply` 归位新增 import；逐项复核现有 673 行结构、13 条断言、
      `D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` / 四清单其余项零改动
- [x] 3.5 生产代码零改动；`git diff` 确认只动这 1 个测试文件、行尾保持纯 CRLF

## 4. 回归（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`）

- [x] 4.1 定向：`mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`
- [x] 4.2 模块全量：`mvn -pl scene-server test`
- [x] 4.3 全模块：`mvn test`

## 5. 静态校验

- [x] 5.1 `mvn spotless:check` 通过
- [x] 5.2 `mvn checkstyle:check` 零新增 WARN
- [x] 5.3 `git diff --check` 无输出
- [x] 5.4 `openspec validate --changes` 与 `openspec validate --specs` 全通过

## 6. 归档与提交

- [x] 6.1 同步新增 capability 主 spec `openspec/specs/battle-layer-scan-gate/spec.md`，
      `openspec archive enforce-battle-layer-scan-gate -y`
- [x] 6.2 归档说明注明：纯 Java 测试门禁重构、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`
      第 4 节**不适用** `SceneServerAnalysis` 回写
- [x] 6.3 `git add` + 本地 `git commit`（不 push），报告 commit hash 与「未 push，由你推送」

## 验证记录

- 前置实测（2.x）：四清单 239 项、0 失效；全库 374 顶层类型；显式 `implements InBattle*` 156 在清单 + 1 漏网；
  一级继承另 2 个未登记（package-private）；根对象不含 `InBattle*`；仅 `BattleMessageHandler` 一个接口 extends 契约。
- 实施（3.x）：`BattleLayerContractTest.java` 单文件 **+65 行**、纯 CRLF（738/738）；新增
  `scanSceneServerClasses()`（纯 JDK 目录遍历 + `Class.forName(..., false, ...)`，加载失败计入 `unloadable` 断言）、
  `everyContractImplementorIsRegistered()` 断言、`assertFalse(result.isEmpty())` 非空防护；
  `SERVICE_CLASSES` +1 `BattleUnitMovementService.class`；现有 13 条断言与四清单其余项零改动；生产代码零改动。
- **负向验证（证明断言非「空扫描假通过」）**：临时摘掉 `BattleUnitMovementService` 的清单项后首次尝试被
  `spotless:check` 以「未使用 import」提前拦下（测试未跑到），改为同时摘掉清单项 + import 后重跑：
  定向 `everyContractImplementorIsRegistered:466` 失败并精确列出
  `com.gzc...battle.move.BattleUnitMovementService`，恢复两处后行尾仍纯 CRLF。
- 回归（4.x，先 export JDK 21）：定向 `BattleLayerContractTest` **14 / 0 / 0**（原 13 + 新 1）；
  模块全量 `mvn -pl scene-server test` **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。
- 静态校验（5.x）：`mvn spotless:check` BUILD SUCCESS；`mvn checkstyle:check` BUILD SUCCESS（零新增 WARN）；
  `git diff --check` 无输出；`openspec validate --changes` **13 / 0**、`--specs` **84 / 0**。
- 归档与提交（6.x）：见本 change 的本地 commit（未 push，由用户推送）。

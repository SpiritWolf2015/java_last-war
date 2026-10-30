## Why

Java 代码格式规范与它的执行点已在上一轮落地（`.codebuddy/rules/Java代码格式规范.md` +
`config/checkstyle.xml` + root pom 的 Spotless），但**存量 863 个源文件一行未清**：
`scene-server` 单模块实测约 6900 条 Checkstyle 违规——行尾空格 2493、import 顺序 2332、
连续空行 787、超 120 字符 685、通配符 import 124、`log`/`logger` 未收敛为 `LOGGER` 116、
未使用 import 90。

不清存量有两个直接代价：一是 C++→Java 移植要在 Java 与 `cpp_lastwar` 原件之间逐行对照
（引用 C++ 行号是硬性要求），格式噪音会显著拖慢考古与 review；二是门禁已生效
（Spotless 绑定 `validate`、`ratchetFrom=origin/main`），此后每个业务改动都会被要求顺手修格式，
产出「业务 + 格式」混杂的 commit，反而更难 review。

因此现在按模块把存量一次性收敛到规范基线，**本 change 只做首批 `scene-server`。**

## What Changes

- **按模块分批收敛存量到格式基线**，首批 `scene-server`（302 个源文件，含 `src/main` 与 `src/test`）。
- **自动项**（Spotless 处理，无人工判断）：行尾空格、未使用 import、import 分组与排序、文件末尾换行。
- **半自动项**（Eclipse formatter 处理，diff 较大、单独 commit）：压缩连续空行、统一续行缩进为 4 空格、
  按 120 行宽重排折行。
- **人工项**（需逐个确认，不可批量盲改）：展开 124 处通配符 import、116 处 `log`/`logger` 重命名为 `LOGGER`、
  685 处超 120 字符的行（长字面量按规范例外保留）。
- **验收口径变更**：`scene-server` 的 Checkstyle `warning` 级别违规收敛到 0；
  `mvn spotless:check` 对该模块全量通过。
- **非目标**：不改任何业务逻辑、不触碰 C++ 移植语义、不动 proto 与消息 ID、不做跨模块重构。

## Capabilities

- **New Capabilities**：`java-code-format` —— Java 源码格式基线的验收口径与分批收敛纪律
  （哪些项由工具强制、哪些项人工确认、每批如何验证）。
- **Modified Capabilities**：无。现有 spec 中没有描述代码格式基线的能力，本 change 不修改任何既有需求。

## Impact

- **代码**：`scene-server/src/main/java`、`scene-server/src/test/java` 全量文件（纯排版变更，
  无语义改动）；`pom.xml` 与 `config/checkstyle.xml` 仅在门禁口径需要收紧时微调。
- **构建**：`mvn compile` 会自动执行 Spotless `check`；本批完成后 `scene-server` 模块全量干净。
- **架构原则（A1–A9）**：本 change **不触及任何业务语义类约束**（A1 BattleSession 职责边界、
  A6 完整复刻 C++、A7 唯一的消息路由归属、A8 冻结的线格式等均不受影响）。
  它与 `.codebuddy/rules/` 下的规则文件是配套关系而非偏离关系。
- **后续批次**：`common` → `gate-server` → `login-server` → `central-server` → `balance-server` →
  `robot-client` → `all-in-one`，每批各开一个同构 change，复用本 change 确立的 `java-code-format` spec。
- **风险**：半自动项对单文件可产生数百行 diff，因此必须与业务 commit 分离提交，且提交前必须编译 +
  跑定向测试，避免把格式化误伤混进业务评审。

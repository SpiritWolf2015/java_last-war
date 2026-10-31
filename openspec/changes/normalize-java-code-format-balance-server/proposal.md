## Why

按 java-code-format spec 的「分批粒度」规定，前五批 scene-server（约 6900 条 → 0）、
common（2387 条 → 0）、gate-server（168 条 → 0）、login-server（536 条 → 0）、
central-server（2357 条 → 0）已完成并归档，**第六批是 balance-server**。

balance-server 的现状（10 个源文件，2026-10-31 实测 196 条违规）：

| 类别 | 条数 | 类别 | 条数 |
|---|---|---|---|
| 行尾空格 | 79 | 文件末尾换行 | 6 |
| import 分组/排序 | 78 | 超 120 字符 | 5 |
| 连续空行 | 19 | 通配符 import | 1 |
| log/logger 未收敛为 LOGGER | 8 | | |

本批是全部 8 个模块中最小的一个（10 个源文件），推进它的理由：

1. 它是收尾阶段的低成本项——前五批的模板、脚本与规范口径已完全固化，
   本批只需跑一遍四段式即可，边际成本接近零。
2. balance-server 承担服务器列表下发（数据源只有 Nacos），
   是客户端进入游戏的第一跳，格式噪音会干扰这条链路的 review。
3. 清完它之后只剩 robot-client 与 all-in-one，
   而 all-in-one 需要先确认 @ComponentScan 的重复处理问题——
   先把无争议的小模块清完，可以留出专门精力处理那个例外。

## What Changes

- 按前五批同一模板清理 balance-server 模块（10 个源文件，含 src/main 与 src/test），
  Checkstyle warning 级违规收敛到 0，mvn -pl balance-server spotless:check 全量通过。
- 自动项（Spotless）：行尾空格、import 分组与排序、文件末尾换行。
- 半自动项（Eclipse formatter）：连续空行、续行缩进、120 行宽折行、大括号位置。
- 人工项：1 处通配符 import 展开（balanceserver.handler.*）；
  8 处 log/logger 字段重命名为 LOGGER；剩余超长行按「可折行则折、长字面量按例外保留」处理。
- 非目标：不改任何业务逻辑、不动服务器列表下发与 Nacos 数据源逻辑、
  不改对外 API 与线格式、不做跨模块重构、不为本批放宽任何既有规范。

## Capabilities

- **New Capabilities**：无。
- **Modified Capabilities**：java-code-format —— 仅更新「分批粒度」scenario 的进度标注
  （scene-server / common / gate-server / login-server / central-server 已完成，balance-server 进行中）。
  不新增验收口径，也不放宽任何既有要求。

## Impact

- **代码**：balance-server/src/main/java、balance-server/src/test/java 全量文件（纯排版变更）。
- **依赖面**：balance-server 依赖 common（已清理），并被 all-in-one 聚合；
  本批验收包含自身编译与全模块测试。
- **构建与配置**：不修改 config/checkstyle.xml、config/eclipse-java-formatter.xml、
  .codebuddy/rules/Java代码格式规范.md 的既有口径；Spotless 门禁配置不变。
- **架构原则（A1–A9）**：本 change 不触及业务语义类约束；
  服务器列表下发与 Nacos 服务发现逻辑只做排版改动（A：Nacos 是强制的、无本地兜底），一行不动。
- **后续批次**：robot-client → all-in-one。

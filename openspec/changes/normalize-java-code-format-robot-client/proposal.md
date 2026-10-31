## Why

按 java-code-format spec 的「分批粒度」规定，前六批 scene-server（约 6900 条 → 0）、
common（2387 条 → 0）、gate-server（168 条 → 0）、login-server（536 条 → 0）、
central-server（2357 条 → 0）、balance-server（196 条 → 0）已完成并归档，
**第七批是 robot-client**。

robot-client 的现状（40 个源文件，2026-10-31 实测 574 条违规）：

| 类别 | 条数 | 类别 | 条数 |
|---|---|---|---|
| 行尾空格 | 330 | 连续空行 | 7 |
| import 分组/排序 | 138 | 重复 import | 3 |
| 超 120 字符 | 36 | 未使用 import | 2 |
| log/logger 未收敛为 LOGGER | 29 | 单句未加括号 | 2 |
| 文件末尾换行 | 15 | 通配符 import | 1 |
| 大括号位置 | 10 | 运算符空白 | 1 |

推进它的理由：

1. 它是倒数第二批，清完之后只剩 all-in-one，
   而 all-in-one 需要先解决 @ComponentScan 的重复处理问题——先把无争议的模块清完。
2. robot-client 是压测客户端而非生产服务，改动风险最低，
   适合在流程末尾快速收尾。
3. 它实现了完整的链路状态机（LS 登录 → BS → GS → 匹配 → SS 进战斗 → 选英雄 → 移动/技能），
   格式噪音会干扰对新接入协议步骤的 review。

## What Changes

- 按前六批同一模板清理 robot-client 模块（40 个源文件，含 src/main 与 src/test），
  Checkstyle warning 级违规收敛到 0，mvn -pl robot-client spotless:check 全量通过。
- 自动项（Spotless）：行尾空格、重复 import、未使用 import、import 分组与排序、文件末尾换行。
- 半自动项（Eclipse formatter）：连续空行、续行缩进、120 行宽折行、大括号位置、运算符空白。
- 人工项：1 处通配符 import 展开（io.netty.channel.*）；
  29 处 log/logger 字段重命名为 LOGGER；补单句大括号（2 处）；
  剩余超长行按「可折行则折、长字面量按例外保留」处理。
- 非目标：不改任何业务逻辑、不动机器人状态机与协议消息序列、
  不改对外 API 与线格式、不做跨模块重构、不为本批放宽任何既有规范。

## Capabilities

- **New Capabilities**：无。
- **Modified Capabilities**：java-code-format —— 仅更新「分批粒度」scenario 的进度标注
  （前六批已完成，robot-client 进行中）。不新增验收口径，也不放宽任何既有要求。

## Impact

- **代码**：robot-client/src/main/java、robot-client/src/test/java 全量文件（纯排版变更）。
- **依赖面**：robot-client 依赖 common（已清理），并被 all-in-one 聚合；
  本模块自身无独立测试类，因此验收以编译 + 全模块测试为准。
- **构建与配置**：不修改 config/checkstyle.xml、config/eclipse-java-formatter.xml、
  .codebuddy/rules/Java代码格式规范.md 的既有口径；Spotless 门禁配置不变。
- **架构原则（A1–A9）**：本 change 不触及业务语义类约束；
  机器人状态机与消息序列（LS 登录 40961 → … → 移动 16409 / 技能 16395）只做排版改动，一行不动。
- **后续批次**：all-in-one（实施前需先确认 @ComponentScan 的重复处理问题）。

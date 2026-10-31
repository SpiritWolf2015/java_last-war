## Why

按 java-code-format spec 的「分批粒度」规定，前七批已全部完成并归档：
scene-server（约 6900 条 → 0）、common（2387 条 → 0）、gate-server（168 条 → 0）、
login-server（536 条 → 0）、central-server（2357 条 → 0）、balance-server（196 条 → 0）、
robot-client（574 条 → 0）。**第八批也是最后一批是 all-in-one**。

all-in-one 的现状（10 个源文件，2026-10-31 实测 237 条违规）：

| 类别 | 条数 | 类别 | 条数 |
|---|---|---|---|
| 行尾空格 | 169 | 文件末尾换行 | 7 |
| import 分组/排序 | 37 | log/logger 未收敛为 LOGGER | 6 |
| 连续空行 | 11 | 大括号位置 | 5 |
| 通配符 import | 1 | 超 120 字符 | 1 |

本批开工前已确认一个前置疑问（前七批 design 的 Open Questions）：
AllInOneApplication 的 @ComponentScan 覆盖 8 个包，但它**不影响**格式清理范围——
实测 mvn -pl all-in-one spotless:check 只匹配 10 个文件，即 all-in-one/src/main/java 下的全部文件。
因此本批的批次边界是清晰的：只清理 all-in-one 自身的 10 个源文件，不涉及任何其它模块。

收尾的意义：清完本批后，八个模块的 Checkstyle warning 全部归零，
增量门禁（ratchetFrom=origin/main）从此只需覆盖新改动，存量清理这条线可以闭环。

## What Changes

- 按前七批同一模板清理 all-in-one 模块（10 个源文件，只有 src/main，无 src/test），
  Checkstyle warning 级违规收敛到 0，mvn -pl all-in-one spotless:check 全量通过。
- 自动项（Spotless）：行尾空格、import 分组与排序、文件末尾换行。
- 半自动项（Eclipse formatter）：连续空行、续行缩进、120 行宽折行、大括号位置。
- 人工项：1 处通配符 import 展开（java.util.*）；6 处 log/logger 字段重命名为 LOGGER；
  剩余 1 条超长行按「可折行则折、长字面量按例外保留」处理。
- 收口动作：把 .codebuddy/rules/Java代码格式规范.md 的「存量清理进度」表更新为全部完成，
  并说明增量门禁此后的工作方式。
- 非目标：不改任何业务逻辑、不动单进程编排逻辑（ServerDependencyGraph / ServerStateManager /
  ServerHealthChecker）与 Netty 服务装配、不改对外 API 与线格式、
  不做跨模块重构、不为本批放宽任何既有规范。

## Capabilities

- **New Capabilities**：无。
- **Modified Capabilities**：java-code-format —— 仅更新「分批粒度」scenario 的进度标注
  （八个模块全部完成）。不新增验收口径，也不放宽任何既有要求。

## Impact

- **代码**：all-in-one/src/main/java 下 10 个文件（纯排版变更）。
- **依赖面**：all-in-one 聚合全部 8 个模块；本模块自身无测试类、且只有 src/main，
  因此验收以编译 + 全模块测试为准（与 robot-client 批次同一口径）。
  @ComponentScan 覆盖 8 个包只影响运行时 bean 装配，不影响本批清理范围（已实测确认）。
- **构建与配置**：不修改 config/checkstyle.xml、config/eclipse-java-formatter.xml 的既有口径；
  Spotless 门禁配置不变。规范文档仅更新进度表与收尾说明。
- **架构原则（A1–A9）**：本 change 不触及业务语义类约束；
  单进程编排与 Netty 服务装配逻辑只做排版改动，一行不动。
- **后续**：存量清理闭环；此后 only 增量门禁生效，不再有批次。

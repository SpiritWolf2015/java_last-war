## Why

按 `java-code-format` spec 的「分批粒度」规定，前两批 `scene-server`（约 6900 条 → 0）与
`common`（2387 条 → 0）已完成并归档，**第三批是 `gate-server`**。

`gate-server` 的现状（14 个源文件，2026-10-31 实测 168 条违规）：

| 类别 | 条数 | 类别 | 条数 |
|---|---|---|---|
| import 分组/排序 | 76 | 连续空行 | 7 |
| 行尾空格 | 46 | 文件末尾换行 | 4 |
| 超 120 字符 | 21 | 未使用 import | 3 |
| `log`/`logger` 未收敛为 `LOGGER` | 9 | 通配符 import | 2 |

规模显著小于前两批，但清理它有三个实际收益：

1. `gate-server` 是客户端与后端之间的**路由中枢**，`gs` 包下的 `GateServerManager` 与
   `UserNetRegistry` 决定消息归属（A7：路由必须唯一归属）；格式噪音会干扰这类代码的 review。
2. 它的依赖 `common` 已清理完毕，本批不会再被 `common` 的格式改动污染 diff。
3. 批次越小越适合验证模板的可复制性——本批可以完整跑一遍「自动项 → 人工项 → 重排 → 收尾」四段式
   并确认其在新模块上仍然顺手，为后续 5 个模块铺路。

## What Changes

- **按前两批同一模板清理 `gate-server` 模块**（14 个源文件，含 `src/main` 与 `src/test`），
  Checkstyle `warning` 级违规收敛到 0，`mvn -pl gate-server spotless:check` 全量通过。
- **自动项**（Spotless）：行尾空格、未使用 import、import 分组与排序、文件末尾换行。
- **半自动项**（Eclipse formatter）：连续空行、续行缩进、120 行宽折行、大括号位置。
- **人工项**：2 处通配符 import 展开（`com.gzc.just.play.last.war.gateserver.handler.*`，
  可由脚本从源码目录读出实际类名）；9 处 `log`/`logger` 字段重命名为 `LOGGER`；
  剩余超长行按「可折行则折、长字符串字面量按例外保留」处理。
- **非目标**：不改任何业务逻辑、不动消息路由规则与消息 ID、不改 `gate-server` 的对外 API、
  不做跨模块重构、不为本批放宽任何既有规范。

## Capabilities

- **New Capabilities**：无。
- **Modified Capabilities**：无。本批完全沿用 `java-code-format` spec 的现有 requirement
  （机械格式项由工具强制、命名与结构项分批收敛、批次不得混入业务改动），
  不新增也不修改任何验收口径。分批进度维护在
  `.codebuddy/rules/Java代码格式规范.md` 的「存量清理进度」表中，不写进 spec。

## Impact

- **代码**：`gate-server/src/main/java`、`gate-server/src/test/java` 全量文件（纯排版变更，无语义改动）。
- **依赖面**：`gate-server` 依赖 `common`（已清理），并被 `all-in-one` 聚合；
  因此本批验收包含 `gate-server` 自身编译与**全模块测试**，确认未影响下游。
- **构建与配置**：不修改 `config/checkstyle.xml`、`config/eclipse-java-formatter.xml`、
  `.codebuddy/rules/Java代码格式规范.md` 的既有口径；Spotless 门禁配置不变。
- **架构原则（A1–A9）**：本 change 不触及业务语义类约束，尤其是 A7（消息路由唯一归属）——
  `GateServerManager` / `UserNetRegistry` 只做排版改动，路由判定逻辑一行不动。
- **后续批次**：`login-server` → `central-server` → `balance-server` → `robot-client` → `all-in-one`。

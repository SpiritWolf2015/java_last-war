## Why

按 java-code-format spec 的「分批粒度」规定，前三批 scene-server（约 6900 条 → 0）、
common（2387 条 → 0）、gate-server（168 条 → 0）已完成并归档，**第四批是 login-server**。

login-server 的现状（16 个源文件，2026-10-31 实测 536 条违规）：

| 类别 | 条数 | 类别 | 条数 |
|---|---|---|---|
| 行尾空格 | 386 | 文件末尾换行 | 13 |
| import 分组/排序 | 88 | 超 120 字符 | 6 |
| 大括号位置 | 22 | 通配符 import | 3 |
| log/logger 未收敛为 LOGGER | 16 | 未使用 import | 1 |

继续推进的理由：

1. login-server 是认证与令牌入口（登录、令牌签发与校验），
   格式噪音会干扰这类安全相关代码的 review。
2. 前三批已把模板、脚本与规范口径全部固化，本批可以直接复用，
   边际成本很低——这正是「按模块分批」策略想要的复利。
3. 它的依赖 common 已清理完毕，本批不会被 common 的格式改动污染 diff。

## What Changes

- 按前三批同一模板清理 login-server 模块（16 个源文件，含 src/main 与 src/test），
  Checkstyle warning 级违规收敛到 0，mvn -pl login-server spotless:check 全量通过。
- 自动项（Spotless）：行尾空格、未使用 import、import 分组与排序、文件末尾换行。
- 半自动项（Eclipse formatter）：大括号位置、连续空行、续行缩进、120 行宽折行。
- 人工项：3 处通配符 import 展开（loginserver.handler.* 两处、java.util.* 一处）；
  16 处 log/logger 字段重命名为 LOGGER；剩余超长行按「可折行则折、长字面量按例外保留」处理。
- 非目标：不改任何业务逻辑、不动认证与令牌逻辑、不改对外 API 与线格式、
  不做跨模块重构、不为本批放宽任何既有规范。

## Capabilities

- **New Capabilities**：无。
- **Modified Capabilities**：java-code-format —— 仅更新「分批粒度」scenario 的进度标注
  （scene-server / common / gate-server 已完成，login-server 进行中）。
  不新增验收口径，也放宽任何既有要求。

## Impact

- **代码**：login-server/src/main/java、login-server/src/test/java 全量文件（纯排版变更，无语义改动）。
- **依赖面**：login-server 依赖 common（已清理），并被 all-in-one 聚合；
  因此本批验收包含 login-server 自身编译与全模块测试。
- **构建与配置**：不修改 config/checkstyle.xml、config/eclipse-java-formatter.xml、
  .codebuddy/rules/Java代码格式规范.md 的既有口径；Spotless 门禁配置不变。
- **架构原则（A1–A9）**：本 change 不触及业务语义类约束。
  认证与令牌相关代码（登录、令牌签发与校验）只做排版改动，逻辑一行不动。
- **后续批次**：central-server → balance-server → robot-client → all-in-one。

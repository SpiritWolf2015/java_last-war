## Why

按 java-code-format spec 的「分批粒度」规定，前四批 scene-server（约 6900 条 → 0）、
common（2387 条 → 0）、gate-server（168 条 → 0）、login-server（536 条 → 0）已完成并归档，
**第五批是 central-server**。

central-server 的现状（134 个源文件，2026-10-31 实测 2357 条违规）：

| 类别 | 条数 | 类别 | 条数 |
|---|---|---|---|
| 行尾空格 | 1312 | 通配符 import | 28 |
| import 分组/排序 | 735 | 文件末尾换行 | 13 |
| 大括号位置 | 106 | 单句未加括号 | 8 |
| 超 120 字符 | 56 | 未使用 import | 2 |
| 连续空行 | 53 | 一行多语句 / switch default / 空白 | 3 |
| log/logger 未收敛为 LOGGER | 41 | | |

本批是规模第二大的模块（仅次于 scene-server），推进它的理由：

1. central-server 承担持久化、排行榜、匹配与房间管理，是业务逻辑最密集的模块之一，
   格式噪音对 review 的干扰也最大。
2. 本批会**首次集中遇到跨模块同名类**（BattleRoom、CacheManager、InventoryManager、
   QuestManager、BattleState）——它们已由 change resolve-duplicate-class-names 登记为 C 类，
   本批按既有口径规避而不越界处理，正好验证「批次不越界」这条协作口径是否可执行。
3. 前四批的模板、脚本与规范口径已全部固化，本批直接复用。

## What Changes

- 按前四批同一模板清理 central-server 模块（134 个源文件，含 src/main 与 src/test），
  Checkstyle warning 级违规收敛到 0，mvn -pl central-server spotless:check 全量通过。
- 自动项（Spotless）：行尾空格、未使用 import、import 分组与排序、文件末尾换行。
- 半自动项（Eclipse formatter）：大括号位置、连续空行、续行缩进、120 行宽折行。
- 人工项：28 处通配符 import 展开（jakarta.persistence.* 12、java.util.* 12、
  centralserver.handler.* 2、static Assertions.* 2）；41 处 log/logger 重命名为 LOGGER；
  补单句大括号（8 处）、switch default（1 处）、一行多语句（1 处）；
  剩余超长行按「可折行则折、长字面量按例外保留」处理。
- 非目标：不改任何业务逻辑、不动持久化与匹配逻辑、不改对外 API 与线格式、
  **不删除或重命名任何同名类**（C 类同名类由 resolve-duplicate-class-names 后续处理）、
  不做跨模块重构、不为本批放宽任何既有规范。

## Capabilities

- **New Capabilities**：无新能力；复用 java-code-format spec。
- **Modified Capabilities**：无。本批不修改任何既有验收口径，
  仅在 spec 中新增一条关于「批次不得越界处理其它 change 已登记问题」的约束（见 specs）。

## Impact

- **代码**：central-server/src/main/java、central-server/src/test/java 全量文件（纯排版变更）。
- **依赖面**：central-server 依赖 common（已清理），并与 scene-server 通过 Netty 通信；
  本批验收包含自身编译与全模块测试。
- **构建与配置**：不修改 config/checkstyle.xml、config/eclipse-java-formatter.xml、
  .codebuddy/rules/Java代码格式规范.md 的既有口径；Spotless 门禁配置不变。
- **架构原则（A1–A9）**：本 change 不触及业务语义类约束；
  持久化、排行榜、匹配与房间管理逻辑只做排版改动，一行不动。
- **后续批次**：balance-server → robot-client → all-in-one。

## Why

`scene-server` 批次（openspec change `normalize-java-code-format`，已归档为
`2026-10-30-normalize-java-code-format`）已把该模块从约 6900 条 Checkstyle 违规收敛到 0，
并沉淀出可复制的分批模板与 `java-code-format` spec。按 spec 中「分批粒度」的规定，
**第二批是 `common`**。

`common` 的现状（140 个源文件，2026-10-30 实测 2387 条违规）：

| 类别 | 条数 | 类别 | 条数 |
|---|---|---|---|
| 行尾空格 | 1619 | 连续空行 | 15 |
| import 分组/排序 | 432 | 未使用 import | 12 |
| 大括号位置 | 85 | 单句未加括号 | 10 |
| 超 120 字符 | 83 | 泛型参数命名 | 12 |
| 文件末尾换行 | 70 | 通配符 import | 9 |
| `log`/`logger` 未收敛为 `LOGGER` | 59 | 重复 import | 1 |

选择 `common` 作为第二批有两个原因：一是它被其余 7 个模块全部依赖，
格式基线统一后，后续批次的 diff 不会再混入 `common` 的格式噪音；
二是本批暴露出的**泛型类型参数命名争议**（`Repository<T, ID>` 这类 Spring Data 风格写法）
需要在规范层定调，越早定调，后续模块越不用返工。

## What Changes

- **按 `scene-server` 批次同一模板清理 `common` 模块**（140 个源文件，含 `src/main` 与 `src/test`），
  Checkstyle `warning` 级违规收敛到 0，`mvn -pl common spotless:check` 全量通过。
- **自动项**（Spotless）：行尾空格、未使用 import、重复 import、import 分组与排序、文件末尾换行。
- **半自动项**（Eclipse formatter）：大括号位置、连续空行、续行缩进、120 行宽折行。
- **人工项**：9 处通配符 import 展开；52 处 `log`/`logger` 字段重命名为 `LOGGER`；
  剩余超长行按「可折行则折、长字符串字面量按例外保留」处理。
- **规范层定调（新增验收口径）**：泛型类型参数允许**描述性大写名**（`ID` / `KEY` / `VALUE`），
  不再强制单字母 `T`。当前 Checkstyle 默认格式 `^[A-Z]$` 会把 `DataAccessService<ID>` 判为违规，
  但 `ID` 表达主键类型比 `T` 更清晰，且是 Spring Data 与 JPA 生态的通行写法。
  该调整同步到 `config/checkstyle.xml` 与 `.codebuddy/rules/Java代码格式规范.md`。
- **非目标**：不改任何业务逻辑、不动 proto 与消息 ID、不改 `common` 的对外 API 与线格式、
  不做跨模块重构。

## Capabilities

- **New Capabilities**：无新能力；本批复用既有 `java-code-format` spec。
- **Modified Capabilities**：`java-code-format` —— 新增一条关于**泛型类型参数命名**的验收口径
  （描述性大写名合法），属于对既有「命名与结构项」要求的补充而非推翻。

## Impact

- **代码**：`common/src/main/java`、`common/src/test/java` 全量文件（纯排版变更，无语义改动）。
- **依赖面**：`common` 被 `scene-server / gate-server / login-server / central-server /
  balance-server / robot-client / all-in-one` 全部依赖，因此本批的验收必须包含
  **全模块编译 + 全模块测试**，而不只是 `common` 自身；这也是本批与 `scene-server` 批次最大的差异。
- **构建与配置**：`config/checkstyle.xml` 调整泛型参数命名格式；
  `.codebuddy/rules/Java代码格式规范.md` 同步该例外。Spotless 门禁配置不变。
- **架构原则（A1–A9）**：本 change 不触及任何业务语义类约束（A1 BattleSession 职责边界、
  A6 完整复刻 C++、A7 唯一消息路由归属、A8 冻结的线格式均不受影响）。
- **后续批次**：`gate-server` → `login-server` → `central-server` → `balance-server` →
  `robot-client` → `all-in-one`，每批各开一个同构 change。

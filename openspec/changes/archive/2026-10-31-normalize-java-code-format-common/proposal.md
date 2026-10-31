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
二是本批首次出现 `Repository<T, ID>` 这类 Spring Data 风格的泛型参数（12 条违规），
需要先把「类型参数到底允许多长」这件事定下来，后续模块才不用返工。

## What Changes

- **按 `scene-server` 批次同一模板清理 `common` 模块**（140 个源文件，含 `src/main` 与 `src/test`），
  Checkstyle `warning` 级违规收敛到 0，`mvn -pl common spotless:check` 全量通过。
- **自动项**（Spotless）：行尾空格、未使用 import、重复 import、import 分组与排序、文件末尾换行。
- **半自动项**（Eclipse formatter）：大括号位置、连续空行、续行缩进、120 行宽折行。
- **人工项**：9 处通配符 import 展开；52 处 `log`/`logger` 字段重命名为 `LOGGER`；
  剩余超长行按「可折行则折、长字符串字面量按例外保留」处理。
- **泛型类型参数收敛为单字母**：`common` 下 12 处 `ID` 泛型参数统一改为单字母 `I`
  （5 个文件：`CacheableRepositoryImpl`、`DataAccessService`、`SQLiteDataAccessService`、
  `RepositoryFactory`、`BaseRepositoryImpl`），并同步 Javadoc 中对该参数的引用，
  同时补 `@param <I>` 说明其语义为主键类型。**不放宽 `ClassTypeParameterName` /
  `MethodTypeParameterName` 规则**，Checkstyle 配置与规范第 2.4 节均保持不变。
- **非目标**：不改任何业务逻辑、不动 proto 与消息 ID、不改 `common` 的对外 API 与线格式、
  不做跨模块重构、不为本批放宽任何既有规范。

## Capabilities

- **New Capabilities**：无新能力；本批复用既有 `java-code-format` spec。
- **Modified Capabilities**：`java-code-format` —— 补充一条关于**被依赖模块验收强度**的口径
  （清理被其它模块编译依赖的模块时，SHALL 额外执行全模块编译与全模块测试）。
  这是对既有「分批清理纪律」要求的补充，不是对命名或排版口径的放宽。

## Impact

- **代码**：`common/src/main/java`、`common/src/test/java` 全量文件（纯排版变更，无语义改动）；
  5 个文件的泛型参数标识符 `ID` → `I`（等价改写，连同 Javadoc 引用同步）。
- **依赖面**：`common` 被 `scene-server / gate-server / login-server / central-server /
  balance-server / robot-client / all-in-one` 全部依赖，因此本批的验收必须包含
  **全模块编译 + 全模块测试**，而不只是 `common` 自身；这是本批与 `scene-server` 批次最大的差异。
- **构建与配置**：不修改 `config/checkstyle.xml`、`config/eclipse-java-formatter.xml` 与
  `.codebuddy/rules/Java代码格式规范.md` 的既有口径；Spotless 门禁配置不变。
- **架构原则（A1–A9）**：本 change 不触及任何业务语义类约束（A1 BattleSession 职责边界、
  A6 完整复刻 C++、A7 唯一消息路由归属、A8 冻结的线格式均不受影响）。
- **后续批次**：`gate-server` → `login-server` → `central-server` → `balance-server` →
  `robot-client` → `all-in-one`，每批各开一个同构 change。

# java-code-format Specification

## Purpose
TBD - created by archiving change normalize-java-code-format. Update Purpose after archive.
## Requirements
### Requirement: 机械格式项由工具强制

仓库内所有 Java 源码 SHALL 满足 Spotless 定义的机械格式项：无行尾空格、无未使用 import、
import 按 `java|javax` → 第三方 → `com.gzc.just.play.last.war` 三组排序、文件末尾有且只有一个换行、
LF 行分隔符、UTF-8 无 BOM、不使用 TAB 缩进。

#### Scenario: 提交前门禁检查

- **WHEN** 开发者对某模块执行 `mvn spotless:check`
- **THEN** 该模块所有 Java 文件 SHALL 无机械格式违规，存在违规时构建 SHALL 失败

#### Scenario: 模块完成存量清理后的验收

- **WHEN** 某模块完成本批清理
- **THEN** `mvn spotless:check` 对该模块 SHALL 通过，且 `mvn checkstyle:check` 的 `warning` 级违规数 SHALL 为 0

### Requirement: 命名与结构项由 Checkstyle 校验并分批收敛

`static final` 字段 SHALL 使用 UPPER_SNAKE_CASE（含日志字段 `LOGGER`）、行宽 SHALL 不超过 120 字符、
`if`/`for`/`while` 的单句循环体 SHALL 带大括号、`switch` SHALL 带 `default`。
上述存量违规 SHALL 按 Maven 模块分批收敛，SHALL NOT 一次性全库重写。

#### Scenario: 日志字段命名

- **WHEN** 某文件中存在 `static final Logger` 字段
- **THEN** 该字段名 SHALL 为 `LOGGER`，命名为 `log` 或 `logger` 时 Checkstyle SHALL 报 `ConstantName` 违规

#### Scenario: 行宽上限

- **WHEN** 某行超过 120 字符且不属于长字面量例外
- **THEN** Checkstyle SHALL 报 `LineLength` 违规

#### Scenario: 分批粒度

- **WHEN** 清理存量代码格式
- **THEN** 每批 SHALL 只覆盖一个 Maven 模块，模块顺序为 scene-server → common → gate-server →
  login-server → central-server → balance-server → robot-client → all-in-one

### Requirement: 格式清理批次不得混入业务改动

每批清理 SHALL 按风险等级拆分为独立 commit（自动项 / 人工项 / 格式化重排），
commit message SHALL 标注 `format-only`；提交前 SHALL 编译通过并跑该模块的定向测试；
SHALL NOT 在同一个 commit 中混合业务逻辑改动。

#### Scenario: 批内提交粒度

- **WHEN** 某模块的自动项、人工项、格式化重排依次完成
- **THEN** 三者 SHALL 分别独立 commit，任一 commit 可单独 `git revert` 而不影响其它 commit

#### Scenario: 批次验收

- **WHEN** 某批次提交前
- **THEN** SHALL 执行 `mvn -pl <模块> -am clean compile` 与该模块测试，两者 SHALL 通过


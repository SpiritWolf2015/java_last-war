## ADDED Requirements

### Requirement: 泛型类型参数允许描述性大写名

泛型类型参数 SHALL 以大写字母开头；除单字母（`T` / `E` / `K` / `V`）外，
SHALL 允许 `ID` / `KEY` / `VALUE` 这类**描述性大写名**，
以适应 Spring Data / JPA 生态中 `Repository<T, ID>` 的既有约定。
SHALL NOT 使用小写开头或带下划线的类型参数名。

#### Scenario: 描述性类型参数合法

- **WHEN** 类或方法声明泛型参数 `<ID>`、`<KEY>`、`<VALUE>`
- **THEN** Checkstyle SHALL NOT 报 `ClassTypeParameterName` / `MethodTypeParameterName` 违规

#### Scenario: 小写类型参数仍被拒绝

- **WHEN** 泛型参数声明为 `<t>` 或 `<id>`
- **THEN** Checkstyle SHALL 报 `ClassTypeParameterName` / `MethodTypeParameterName` 违规

## MODIFIED Requirements

### Requirement: 命名与结构项由 Checkstyle 校验并分批收敛

`static final` 字段 SHALL 使用 UPPER_SNAKE_CASE（含日志字段 `LOGGER`）、行宽 SHALL 不超过 120 字符、
`if`/`for`/`while` 的单句循环体 SHALL 带大括号、`switch` SHALL 带 `default`、
泛型类型参数 SHALL 符合「大写开头、允许描述性大写名」的格式。
上述存量违规 SHALL 按 Maven 模块分批收敛，SHALL NOT 一次性全库重写。

#### Scenario: 日志字段命名

- **WHEN** 某文件中存在 `static final Logger` 字段
- **THEN** 该字段名 SHALL 为 `LOGGER`，命名为 `log` 或 `logger` 时 Checkstyle SHALL 报 `ConstantName` 违规

#### Scenario: 行宽上限

- **WHEN** 某行超过 120 字符且不属于长字面量例外
- **THEN** Checkstyle SHALL 报 `LineLength` 违规

#### Scenario: 分批粒度

- **WHEN** 清理存量代码格式
- **THEN** 每批 SHALL 只覆盖一个 Maven 模块，模块顺序为 scene-server（已完成）→ common →
  gate-server → login-server → central-server → balance-server → robot-client → all-in-one

#### Scenario: 被依赖模块的验收强度

- **WHEN** 清理的模块被其它模块编译依赖（如 `common`）
- **THEN** 除该模块自身测试外，SHALL 额外执行全模块编译与全模块测试，
  SHALL NOT 仅以该模块自身测试通过作为验收结论

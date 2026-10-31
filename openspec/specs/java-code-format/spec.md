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

static final 字段 SHALL 使用 UPPER_SNAKE_CASE（含日志字段 LOGGER）、行宽 SHALL 不超过 120 字符、
if/for/while 的单句循环体 SHALL 带大括号、switch SHALL 带 default、
泛型类型参数 SHALL 为单个大写字母（T / E / K / V / I 等），必要时以 T 结尾；
描述性名字（如 ID）SHALL 收敛为单字母，其语义由中文 Javadoc 说明。
Javadoc 注释 SHALL 紧贴其描述的元素，中间 SHALL NOT 有空行，
且该要求 SHALL 由 Checkstyle 规则执行（不依赖人工 review）。
上述存量违规 SHALL 按 Maven 模块分批收敛，SHALL NOT 一次性全库重写。

#### Scenario: 日志字段命名

- **WHEN** 某文件中存在 static final Logger 字段
- **THEN** 该字段名 SHALL 为 LOGGER，命名为 log 或 logger 时 Checkstyle SHALL 报 ConstantName 违规

#### Scenario: Javadoc 必须紧贴元素

- **WHEN** `/** ... */` 与其描述的字段 / 方法 / 内部类之间存在空行
- **THEN** Checkstyle SHALL 报违规，清理时 SHALL 删除该空行使注释紧贴元素

#### Scenario: 分节与分组标题注释不在本要求范围内

- **WHEN** 单行注释是分节标题或字段分组标题（如 `// ====== Getter和Setter ======`、`// 基础信息`）
- **THEN** SHALL 允许其与后续元素之间保留空行，SHALL NOT 强行紧贴
  （分节标题不等于对单个元素的说明，紧贴会造成误读）

#### Scenario: 行宽上限

- **WHEN** 某行超过 120 字符且不属于长字面量例外
- **THEN** Checkstyle SHALL 报 LineLength 违规

#### Scenario: 分批粒度

- **WHEN** 清理存量代码格式
- **THEN** 每批 SHALL 只覆盖一个 Maven 模块，模块顺序为 scene-server（已完成）→ common（已完成）→
  gate-server（已完成）→ login-server（已完成）→ central-server（已完成）→ balance-server（已完成）→
  robot-client（已完成）→ all-in-one（已完成）；存量清理完成后不再有批次，
  此后 SHALL 由增量门禁（Spotless ratchetFrom=origin/main）覆盖新改动

### Requirement: 格式清理批次不得混入业务改动

每批清理 SHALL 按风险等级拆分为独立 commit（自动项 / 人工项 / 格式化重排），
commit message SHALL 标注 `format-only`；提交前 SHALL 编译通过并跑该模块的定向测试；
SHALL NOT 在同一个 commit 中混合业务逻辑改动。

#### Scenario: 批内提交粒度

- **WHEN** 某模块的自动项、人工项、格式化重排依次完成
- **THEN** 三者 SHALL 分别独立 commit，任一 commit 可单独 `git revert` 而不影响其它 commit

#### Scenario: 被依赖模块的验收强度

- **WHEN** 清理的模块被其它模块编译依赖（如 `common`）
- **THEN** 除该模块自身测试外，SHALL 额外执行全模块编译与全模块测试，
  SHALL NOT 仅以该模块自身测试通过作为验收结论

### Requirement: 格式清理不得改变代码行为

批次清理 SHALL 只改变排版（缩进、空行、折行、import 组织）与标识符命名，
SHALL NOT 改变控制流、判定逻辑、字符串字面量内容与协议字节。

#### Scenario: 路由与判定逻辑保持等价

- **WHEN** 清理含消息路由判定的模块（如 `gate-server` 按 `(namespace, msgId)` 判定消息归属的代码）
- **THEN** 判定条件与分支 SHALL 保持等价，仅排版发生变化，
  SHALL NOT 出现条件、分支顺序或返回值的改动

#### Scenario: 日志输出文本保持不变

- **WHEN** 重命名字段（如 `log` → `LOGGER`）或对超长行折行时
- **THEN** 日志消息模板等字符串字面量的内容 SHALL 保持不变，
  SHALL NOT 把字符串内部的文本一并替换

#### Scenario: 验证方式

- **WHEN** 一批清理提交前
- **THEN** SHALL 执行该模块编译与该模块测试，被其它模块依赖时 SHALL 额外执行全模块测试，
  并以「中文字符数守恒」等差分校验确认注释内容未被破坏

### Requirement: 格式批次不得越界处理其它 change 已登记的结构性问题

格式清理批次 SHALL 只改变排版与命名；遇到已由其它 change 登记的结构性问题
（如同名类、冗余实现、职责划分）时，SHALL 按既有口径规避，
SHALL NOT 在该批次内顺手删除、重命名或重构。

#### Scenario: 批次内遇到同名类

- **WHEN** 清理批次遇到跨模块同名类（如 central-server 的 BattleRoom、CacheManager、QuestManager）
- **THEN** SHALL 保留全限定名或用折行规避，SHALL NOT 删除或重命名其中任何一份

#### Scenario: 结构性改动需要独立核查

- **WHEN** 某个结构性问题需要反射 / Spring 注解 / 组件扫描等核查才能安全处理
- **THEN** SHALL 由独立 change 承载，SHALL NOT 混入 format-only commit

#### Scenario: 保持批次可单独回滚

- **WHEN** 一批清理提交完成
- **THEN** 每个 commit SHALL 保持「纯格式或等价改名」性质，任一 commit 可单独 git revert
  而不影响业务改动与其它 commit


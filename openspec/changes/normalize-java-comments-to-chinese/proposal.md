## Why

项目已有既定事实：源码注释**主体是中文**（实测 10293 行中文注释），但因为早期样板代码、IDE 自动生成、
以及从 C++/第三方示例拷贝过来的类头，仍残留一批纯英文注释——实测 **1822 行、分布在 352 个文件**：

| 模块 | 英文注释行 | 文件数 |
|---|---|---|
| scene-server | 880 | 228 |
| common | 676 | 53 |
| central-server | 130 | 41 |
| robot-client | 102 | 17 |
| login-server | 13 | 6 |
| balance-server | 12 | 3 |
| gate-server | 7 | 2 |
| all-in-one | 2 | 2 |

这些英文注释让同一个文件里出现两种语言的说明（例如一个类的 Javadoc 是英文、方法内注释是中文），
阅读时需要来回切换；更麻烦的是移植场景——C++ 原件 `cpp_lastwar` 的注释是中文（GBK），
Java 侧若对同一段逻辑用英文注释，考古对照时无法一一对应，后续移植者要重新读一遍 C++ 才能接上。

本 change 是新规则 `.codebuddy/rules/Java注释与日志语言规则.md` 的第一批存量清理（注释方向），
日志方向由 `normalize-log-messages-to-english` 承载，两者互不重叠。

## What Changes

- 把上述 1822 行纯英文注释**逐行翻译为简体中文**，只改注释、不改代码、不改日志字符串。
- 翻译按模块分批提交（见 tasks），每批跑对应模块测试，最后跑全量 `mvn test`。
- 明确**不翻译**（规则第 4 节例外）并保持英文原文：
  - URL、文件路径、配置项键名
  - 类名 / 方法名 / 字段名 / 枚举值 / 包名 / 注解名
  - Javadoc 标签名本身（`@param`、`@return`、`@throws`）与 `@version 1.0` / `@author` 这类无说明文字的标签行
  - 引用的 C++ / proto 原始代码片段与其行号（如 `// C++ CMatchMgr.cpp:28 ...`），只对围绕它的说明文字负责
  - 第三方 license 头、`target/` 与 `generated-sources/` 下的生成产物
  - `TODO` / `FIXME` 标记词本身保留英文（便于全局检索），其后说明改为中文
- 明确**不改**：代码逻辑、字符串字面量（含日志消息）、注释里引用的 C++ 行号、`docs/` 与 `openspec/` 文档。

## Capabilities

### New Capabilities

- `java-comment-language`：Java 源码注释（行注释 / 块注释 / Javadoc 描述文字）使用简体中文的约束
  与例外清单；存量英文注释的清理范围与验收方式。

### Modified Capabilities

（无。）

## Impact

- 触及 `common` / `scene-server` / `gate-server` / `login-server` / `central-server` /
  `balance-server` / `robot-client` / `all-in-one` 共 352 个 `.java` 文件，**仅注释行**。
- 风险与规避：
  - **翻译动作污染代码**：SHALL 只改注释，禁止顺手重构；每批 `git diff --stat` 复核行数吻合。
  - **误改字符串字面量**：注释与字符串字面量同行的情况（如 `// fallback to "AUTO"`）需逐行人眼确认；
    批量替换后 SHALL 至少抽查每模块 3 个文件。
  - **编码与行尾**：文件是 UTF-8；批量改写 SHALL NOT 改变行尾（`sed -i` 会把 CRLF 改 LF，
    提交前用 `git diff --stat` 剔除“整文件被重写”的假改动）。
- 功能影响：无（注释不参与编译期语义）。
- 回归：每批 `mvn -pl <模块> -am test`；收尾 `mvn clean install -DskipTests` + 全量 `mvn test`。
- 验收：全库英文注释行归零（例外项除外），中文注释行数不减少。

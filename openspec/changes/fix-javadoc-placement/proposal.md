## Why

存量清理跑完八批后复查发现一类遗漏：`/** ... */` 与它描述的字段/方法之间隔了一个空行。
用户以 BattleSession.java 的 navMap / playerRuntimeService / unitRegistry 三个字段为例指出：

```java
/** battle 使用的导航网格（按 mapId 绑定）。 */

private volatile GridNavMap navMap;
```

全库实测 **37 处**（scene-server 31、robot-client 2、common 2、central-server 1、all-in-one 1）。

遗漏的原因是双向的：

1. **Checkstyle 没有对应规则**：现有规则集能查行尾空格、import、行宽、大括号，
   但没有一条检查「注释与元素之间是否有空行」，所以这类问题从没进过报告。
2. **formatter 会保留存量空行**：`number_of_empty_lines_to_preserve=1` 允许保留 1 个空行，
   于是八批重排都原样放过了这些空行——它只负责「不乱改」，不负责「修好」。

必须修的直接理由：**隔了一行的 Javadoc 在 IDE 里不再被识别为该元素的文档**。
鼠标悬停看不到说明、调用点不显示提示，注释等于白写。
规范 2.6 规则 25 已明确要求注释紧贴元素，但缺少执行点，所以一直没落地。

## What Changes

- **删除 37 处 Javadoc 与其描述元素之间的空行**，使 Javadoc 紧贴字段/方法/内部类。
- **新增 Checkstyle 规则做防回归**：用 `RegexpMultiline` 检测
  `*/` 之后紧跟空行再跟声明的形态并报错，让这类问题从此进入 `mvn checkstyle:check` 报告。
- **同步规范文档**：在 `.codebuddy/rules/Java代码格式规范.md` 规则 25 下注明执行点
  （Checkstyle 规则 + formatter 只保留不修）。

**非目标（重要）**：

- **不改单行注释（`//`）与元素之间的空行**。全库另有 163 处，其中约 105 处是分节标题
  （`// ====== Getter和Setter ======`、`// ---------- 各表加载 ----------`），
  另有一部分是**字段分组标题**（`// 基础信息`、`// 移动`、`// 战斗相关` + 空行 + 一组字段）。
  这两类把注释贴到下一个元素上会造成语义错误——分节标题不等于对单个元素的说明。
  它们需要人工逐条判断，本 change 不做，另开 change 处理。
- 不改注释文本内容，只调整空行。
- 不动任何业务逻辑。

## Capabilities

- **New Capabilities**：无新能力；本 change 属于 `java-code-format` spec 覆盖范围内的遗漏项修补。
- **Modified Capabilities**：`java-code-format` —— 在「命名与结构项」中新增一条关于
  **注释紧贴元素**的可执行要求（此前只有规范文字，没有 Checkstyle 规则支撑）。

## Impact

- **代码**：约 20 个文件的 37 处空行调整（纯排版，注释文本一字不改）。
- **工具链**：`config/checkstyle.xml` 新增 1 条 `RegexpMultiline` 规则；
  `config/eclipse-java-formatter.xml` 不改（它负责保留而非修复，行为不变）。
- **验证**：改动后需确认 formatter 不会把空行加回来——
  `blank_lines_before_field=1` 的空行加在 Javadoc 之前而非 Javadoc 与元素之间，
  以「修复后重跑 spotless:apply 仍然归零」作为验收。
- **后续**：单行注释的 163 处另开 change 人工判断处理。

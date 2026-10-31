## Context

八批存量清理把 Checkstyle warning 从约 13400 条降到 0，但那 0 只覆盖**规则集里有的检查项**。
本 change 处理的是规则集之外的遗漏：`/** ... */` 与元素之间的空行。

实测全库 37 处，形如：

```java
/** 玩家运行态 / 英雄运行态服务。 */

private final BattlePlayerRuntimeService playerRuntimeService = new BattlePlayerRuntimeService();
```

为什么前八批没发现：

1. Checkstyle 规则集里没有检查注释与元素距离的条目。
2. Eclipse formatter 的 `number_of_empty_lines_to_preserve=1` 会**保留**存量的 1 个空行——
   formatter 的定位是「重排一致」而不是「修正语义」，它不会把这段空行删掉。
3. 批次验收口径是「Checkstyle warning 为 0」，既然没有规则，自然无从暴露。

## 为什么只修 Javadoc 类

单行注释（`//`）与元素之间的空行有 163 处，但性质分三种，自动处理会出错：

| 类型 | 形态 | 是否应紧贴 |
|---|---|---|
| Javadoc 块 | `/** 说明 */` + 空行 + 元素 | **是**（IDE 只识别紧贴的 Javadoc） |
| 分节标题 | `// ====== Getter和Setter ======` + 空行 + 元素 | 否（标题不等于对单个元素的说明） |
| 字段分组标题 | `// 基础信息` + 空行 + 一组字段 | 否（描述的是整组字段，贴到第一个字段上会误读） |
| 方法内变量说明 | `// 从消息中解析服务器状态` + 空行 + 变量声明 | 是（描述的就是下一句） |

分节标题约 105 处，字段分组标题与方法内变量说明混在剩下 58 处里，**无法用正则可靠区分**：
`// 基础信息`（分组）与 `// 从消息中解析服务器状态`（描述下一句）在字面上没有可判别的差异。
因此本 change 只处理判据 100% 可靠的 Javadoc 类；剩余的留作人工判断的后续 change。

## Goals / Non-Goals

**Goals:**

- 37 处 Javadoc 紧贴其描述的元素。
- 新增 Checkstyle 规则，使此类问题可检测、不再静默回归。
- 规范文档注明执行点。

**Non-Goals:**

- 不动单行注释与元素之间的 163 处空行（需人工判断，另开 change）。
- 不改注释文本。
- 不改 formatter 配置（它的保留语义是有意的，改它会影响所有模块的空行策略）。

## Decisions

**决策 1：用 RegexpMultiline 新增检测规则，而不是依赖 review**

规范要求「注释紧贴元素」，但没有执行点就不会被执行——这正是本次遗漏的根因。
新增规则：

```xml
<module name="RegexpMultiline">
  <property name="format" value="\*/(\r?\n)[ \t]*(\r?\n)[ \t]*(?=(?:@|public|protected|private|static|final|abstract|class|interface|enum|record|volatile|transient))\s"/>
  <property name="message" value="Javadoc 必须紧贴其描述的元素，中间不允许有空行"/>
</module>
```

**决策 2：不改 formatter 配置**

`number_of_empty_lines_to_preserve=1` 的作用是避免 formatter 压缩作者有意保留的空行，
这是合理设计。本次遗漏不能靠改它来「一并修好」——那会波及所有模块已有的空行排版。
正确做法是手工修掉这 37 处，再用 Checkstyle 规则守住。

**决策 3：修复顺序——先删空行，再跑 formatter 验证**

删除空行后必须重跑 `spotless:apply`，确认 formatter 不会把空行加回来。
若加回来，说明 `blank_lines_before_field` 的插入位置在 Javadoc 之后（与预期不符），
则需要另行调整配置——以实测结果为准，不预先假设。

## Risks / Trade-offs

- **[formatter 把空行加回来]** → 决策 3 的验证步骤；若复现，改为调整 formatter 的注释相关设置并重新验证。
- **[误删分节 Javadoc 的空行]** → 本 change 只处理「Javadoc 块 + 空行 + 声明」这一形态；
  Javadoc 作为元素文档，紧贴是唯一正确解，不存在分节 Javadoc 的语义。
- **[规则误报]** → 新规则的正则带正向预查，只在 `*/` 后紧跟空行且下一行是声明时命中；
  加规则后跑一次全库 checkstyle 确认无新增误报。
- **[单行注释类被遗漏]** → 已在 proposal 与本文档明确列出并说明原因，另开 change 处理，不静默放过。

## Migration Plan

1. 全库扫描定位 37 处（已做）。
2. 脚本删除 Javadoc 与元素之间的空行。
3. 重跑 `mvn spotless:apply` 验证空行未回归。
4. 新增 Checkstyle 规则，跑全库 `checkstyle:check` 确认 37 处已消失且无误报。
5. 更新规范文档规则 25 的执行点说明。
6. 验收：编译通过、全模块 `mvn test` 通过、八个模块 Checkstyle 仍为 0。
7. 回滚：纯空行改动，git revert 即可。

## Open Questions

- 单行注释的 163 处（105 分节 + 58 待判断）是否值得继续处理？
  其中方法内变量说明（如 balance-server 的 10 处）紧贴是明确的，可以单独成批；
  字段分组标题建议保留现状并在规范里承认其合法性。本 change 不处理，留待决定。

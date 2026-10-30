## Context

上一轮已交付 Java 代码格式规范与其执行点：`.codebuddy/rules/Java代码格式规范.md`（4 空格、
行宽 120、`LOGGER`、字段 Javadoc 紧贴）、`config/eclipse-java-formatter.xml`、
`config/checkstyle.xml`、`.editorconfig`，以及 root pom 中的 Spotless（`ratchetFrom=origin/main`，
绑定 `validate`）与 Checkstyle（`severity=warning`、`failOnViolation=false`）。

存量现状（`scene-server` 单模块，302 个源文件，2026-10-30 实测约 6900 条违规）：

| 类别 | 条数 | 可自动修 |
|---|---|---|
| 行尾空格 | 2493 | 是（Spotless） |
| import 分组/排序 | 2332 | 是（Spotless） |
| 连续空行 | 787 | 是（Eclipse formatter） |
| 超 120 字符 | 685 | 部分（代码可折，长字面量需人工） |
| 通配符 import | 124 | 否（需人工确认类名冲突） |
| `log`/`logger` → `LOGGER` | 116 | 半自动（需逐文件排查同名局部变量） |
| 未使用 import | 90 | 是（Spotless） |

关键约束：C++→Java 移植要求注释与 `cpp_lastwar` 原件逐行对照，中文注释**不可被 formatter 折行破坏**；
门禁的 `ratchetFrom` 机制只对「相对 origin/main 有变更」的文件生效，清理存量必须先绕开它。

## Goals / Non-Goals

**Goals:**

- 把 `scene-server` 全量收敛到规范基线：`mvn spotless:check` 通过、Checkstyle `warning` 级违规为 0。
- 产出一套可复制到后续 7 个模块的分批模板（顺序、命令、验收口径、commit 粒度）。
- 全程零语义变更：编译通过、既有测试全绿、`git diff` 不含逻辑改动。

**Non-Goals:**

- 不改任何业务逻辑、不改 C++ 移植语义、不动 proto 与消息 ID。
- 不做类拆分 / 方法重命名 / 依赖注入改造等结构性重构。
- 不在本批处理 `scene-server` 以外的模块。
- 不修改规范本身（规范已在上一轮定稿，本 change 只消费它）。

## Decisions

**决策 1：分批粒度按 Maven 模块，不按包或目录**

理由：Spotless 与 Checkstyle 都以模块为执行单元，验收边界天然清晰；`git diff --stat` 可按模块
一次性 review；单批规模可控（`scene-server` 302 文件，约 6900 条）。
备选：按包分批（边界需人工圈定、易漏）／一次性全库（diff 数万行，无法 review）——均不采纳。

**决策 2：自动项、人工项、格式化重排分为三个独立 commit**

理由：三者的风险等级完全不同。自动项（行尾空格 / 未使用 import / import 排序）语义零风险；
人工项（通配符 import 展开、`LOGGER` 重命名）需逐个确认；格式化重排（Eclipse formatter）
会改续行缩进与空行，单文件可达数百行 diff。分开提交后 review 可分级、回滚可定点。
备选：合并为一个 commit——无法通过 review 分辨风险，不采纳。

**决策 3：清理存量时绕开 `ratchetFrom`，且不得改动 pom 中的默认配置**

理由：`ratchetFrom=origin/main` 是门禁的核心机制（保证日常业务改动不被全库格式噪音污染），
清理存量只是例外场景。优先用命令行属性覆盖（不落盘）；若该属性不被支持，则临时注释 pom 的
`ratchetFrom` 并在同一批次内恢复，**禁止**把「去掉 ratchetFrom」作为持久化配置提交。

**决策 4：通配符 import 与 `LOGGER` 重命名由人工逐文件处理，禁止全库 sed**

理由：展开 `import java.util.*` 后可能引入同名类冲突（如 `java.util.List` 与 `java.awt.List`），
工具无法判断；`logger` 可能与局部变量同名，全局替换会误伤。
做法：按文件 grep → 确认无同名冲突 → Edit 精确替换 → 立即编译验证。

**决策 5：行宽超标优先交给 formatter，剩余项人工判定**

理由：代码行（参数列表、方法链、条件表达式）可由 Eclipse formatter 按 120 折行；
真正的例外只有长字符串字面量、URL、SQL / JSON 片段——按规范第 4 节例外保留。
做法：先跑 formatter，再统计剩余 `LineLength`，逐条判定「可折行」还是「例外保留」。

## Risks / Trade-offs

- **[格式化重排产生大 diff]** → 单独 commit 并标注 `format-only`；review 只看编译与测试结果，
  不逐行审格式；必要时 `git revert` 该 commit 不影响其它批次。
- **[中文注释被折行破坏]** → `eclipse-java-formatter.xml` 已关闭 `comment.format_*` 系列；
  跑完后抽样 `git diff` 确认注释文本未被改动，发现即回退该步。
- **[通配符 import 展开后编译失败]** → 逐文件展开并立即编译，不批量展开后统一编译。
- **[CRLF/LF 混用造成整文件重写]** → `core.autocrlf=true`，提交时归一为 LF；
  每步结束后用 `git diff --stat` 核对改动量，出现整文件重写立即排查。
- **[测试代码长字面量被折行改变预期值]** → formatter 不在字符串字面量内部折行；
  批内跑 `scene-server` 全量测试（163 个）确认。
- **[批次与业务改动冲突]** → 每批独立 commit，批次进行中不启动下一批。

## Migration Plan

1. 记录基线：`mvn -pl scene-server checkstyle:check` 导出违规数与分类。
2. 自动项：绕开 ratchetFrom 跑 `spotless:apply`（行尾空格 / 未使用 import / import 排序 / 末尾换行）→ commit A。
3. 人工项：展开 124 处通配符 import、116 处 `log`/`logger` → `LOGGER` → 编译 → commit B。
4. 半自动项：`spotless:apply@format-full`（压连续空行、统一续行缩进、120 行宽折行）→ commit C。
5. 收尾：处理剩余 `LineLength`，逐条判定折行或例外 → commit D。
6. 验收：`spotless:check` 通过、`checkstyle:check` 的 warning 为 0、
   `mvn -pl scene-server test` 全绿、`mvn -pl scene-server -am clean compile` 通过。
7. 回滚：任一 commit 可单独 `git revert`；纯格式 commit 之间无依赖。

## Open Questions

- 是否需要在全部 8 个模块清理完成后，再统一把 Checkstyle 提升为 `failOnViolation=true`
  （当前为避免存量阻塞构建而设为 false）。
- `all-in-one` 模块通过 `@ComponentScan` 覆盖全部 8 个包，其格式清理是否会与其它模块重复处理
  同一批文件（需在实施该批时确认扫描范围）。

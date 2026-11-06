> 前置：本 change 为纯文档修复，不需要 JDK 21 / `mvn`；只写 `java_last-war` 内文件、不 git push。

## 1. 基线诊断与 artifacts

- [x] 1.1 逐文件实证 9 个失败 spec 的缺失段并分类为 A（6 个缺标题 + `## Purpose`）/ B（3 个缺 `## Requirements` 段标题），记录于 design Context 表。验收：`openspec validate --specs` 失败清单与分类一致。
- [x] 1.2 实测 9 个文件行尾（A 类纯 LF、B 类纯 CRLF），确认插入点（A 类首行为 `## Requirements`；B 类首个 `### Requirement:` 前）。验收：行尾统计无混合文件。
- [x] 1.3 建四个 artifacts（proposal / design / specs / tasks）。验收：`openspec validate --strict` 通过。

## 2. 补齐结构段

- [x] 2.1 为 6 个 A 类主 spec 前置 `# <cap> Specification` 标题与 `## Purpose` 段（用途文案见 design D4，从既有 requirement 提炼）。触及 `openspec/specs/{battle-context-residual-refinement,battle-hero-intent-state,battle-object-graph-composition,battle-player-lookup-injection,battle-unit-context-segregation,hero-ifai-ownership}/spec.md`；落点 `openspec/specs/`。验收：每个文件首行为标题、含中文 `## Purpose`，且 `## Requirements` 与全部 requirement / scenario 文本原样保留，行尾仍为 LF。 **已落地**：6 个文件各 +6 行、零删除；requirement / scenario 数量逐一复核不变（3/6、2/4、12/28、1/3、1/3、1/3）；行尾保持纯 LF。
- [x] 2.2 为 3 个 B 类主 spec 在 Purpose 正文与首个 `### Requirement:` 之间插入 `## Requirements` 段标题。触及 `openspec/specs/{battle-object-id-allocation,battle-unit-registration-conflict,battle-unit-session-binding}/spec.md`；落点 `openspec/specs/`。验收：Purpose 正文原样保留、新增且仅新增一个 `## Requirements` 段标题，行尾仍为 CRLF。 **已落地**：3 个文件各 +3 行（空行 + `## Requirements` + 空行）、零删除；Purpose 正文原样保留，每文件恰有 1 个 `## Requirements`；行尾保持纯 CRLF。

## 3. 验证与归档注记

- [x] 3.1 跑 `openspec validate --specs`。验收：9 failed → 0 failed，其余 69 项保持通过；复核 9 个文件 requirement / scenario 数量与修复前一致。 **已实证**：`openspec validate --specs` 由 69 passed / 9 failed 变为 **78 passed / 0 failed**；9 个文件 requirement / scenario 数量修复前后逐一相等。
- [x] 3.2 跑 `openspec validate --changes` 与 `openspec validate --strict`。验收：均通过；9 个文件行尾复核（6 LF / 3 CRLF）无变化、`git diff` 无整文件重写。 **已实证**：`openspec validate --changes` 14 passed / 0 failed、`validate --strict` 通过；9 个文件复核为纯行尾（6 LF / 3 CRLF）、`git diff --stat` 为 9 files / 45 insertions / 0 deletions，无整文件重写。
- [x] 3.3 在 proposal Impact 与 design Migration Plan 中写明归档注记要求（纯 spec 结构修复、无 C++ 语义变更、不同步 `SceneServerAnalysis`，见 `移植文档沉淀规则.md` 第 4 节）与 `spec-structure-compliance` delta 同步步骤，留归档阶段执行。

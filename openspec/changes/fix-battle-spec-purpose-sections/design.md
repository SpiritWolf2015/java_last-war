## Context

`openspec validate --specs` 的 9 个失败项经逐文件实证后分成两类，不是单纯的「缺用途章节」：

| 类别 | 数量 | 文件 | 缺失段 | 行尾 |
|---|---|---|---|---|
| A | 6 | `battle-context-residual-refinement`、`battle-hero-intent-state`、`battle-object-graph-composition`、`battle-player-lookup-injection`、`battle-unit-context-segregation`、`hero-ifai-ownership` | `# <cap> Specification` 标题 + `## Purpose` 段（已有 `## Requirements`） | 纯 LF |
| B | 3 | `battle-object-id-allocation`、`battle-unit-registration-conflict`、`battle-unit-session-binding` | `## Requirements` 段标题（已有标题与 Purpose 正文） | 纯 CRLF |

CLI 报错：`Spec must have a Purpose section. Missing required sections. Expected headers: "## Purpose" and "## Requirements".` 即两个二级段必须同时存在。因此只补 Purpose 无法让 3 个 B 类通过，必须一并补 `## Requirements`。

## Goals / Non-Goals

**Goals**：9 个主 spec 通过 `openspec validate --specs`；每个 capability 有可读的中文用途章节；把结构要求固化，避免后续归档重犯。

**Non-Goals**：不新增 / 修改 / 删除任何 requirement 或 scenario；不改 Java 代码、协议、数值、线格式、C++ 语义结论；不动 `SceneServerAnalysis`；不批量重写行尾。

## Decisions

### D1 · 只补结构段，不重述 requirement

`## Purpose` 是 spec 元数据，不由 openspec 的 delta 机制（ADDED / MODIFIED / REMOVED / RENAMED Requirements）承载。本次 9 个 requirement 语义零变更，若用 `## MODIFIED Requirements` 重述，按 `openspec instructions specs` 必须复制完整 requirement 块，归档同步时会覆盖主 spec，反而引入「部分内容丢失细节」的风险。故 9 个主 spec 由 tasks 直接改文件，delta spec 只承载新增的结构约束。

### D2 · 新增 `spec-structure-compliance` capability

spec-driven schema 要求 `specs/**/*.md` 存在且合规。本次需要一个 delta spec 文件，故把踩到的坑固化为一条可校验约束：主 spec 必须包含标题 / Purpose / Requirements 三段，且补结构段 SHALL NOT 改动 requirement / scenario 语义。这既满足 artifact 完整性，也符合本仓库「规范类约束必须有强制执行点」的既有教训——后续归档同步主 spec 时可据此校验。

### D3 · 行尾按原文件保持

A 类纯 LF、B 类纯 CRLF。修复脚本按各文件实测 EOL 构造插入文本，用 `newline=''` 读写，不整文件转换；验证时复核行尾数量不变。避免 `Edit` 对混合行尾文件的整体规范化，也避免产生整文件假 diff。

### D4 · Purpose 文案来源

A 类 6 个用途章节从该 spec 既有的 `### Requirement:` 标题与首段正文提炼，忠实复述其约束边界，不引入新结论、不引用未核实的实现细节。B 类 3 个已有 Purpose 正文，原样保留，只在正文与首个 requirement 之间插入段标题。

## Risks / Trade-offs

- **[新增一个 capability 是否偏重]** → 相比放一个「无 requirement 的占位 delta」（会被 `validate --strict` 判格式失败）或 9 个假 MODIFIED delta，新增 1 条结构约束是成本最低且有防御价值的方案。
- **[主 spec 被直接修改而非经归档同步]** → Purpose 段本就不由 delta 承载；tasks 明列 9 个文件、逐文件可核查，且 D1 已论证重述 requirement 的风险更大。
- **[归档时同步 `spec-structure-compliance`]** → 归档阶段需把该 delta 同步为 `openspec/specs/spec-structure-compliance/spec.md`（含 `## Purpose` 与 `## Requirements` 三段，自身即合规），不触碰 9 个已修复的主 spec。

## Migration Plan

1. 建四个 artifacts（本轮）。
2. 按 A / B 两类分别修 9 个主 spec 文件（脚本 + 逐文件复核）。
3. `openspec validate --specs` 由 9 failed → 0 failed；`openspec validate --changes` 通过；行尾复核。
4. 归档时同步 `spec-structure-compliance` 主 spec，归档说明注明「无 C++ 语义变更，不同步 SceneServerAnalysis」。

不做灰度、无回滚风险（纯文本插入，可用本地 `git revert`）。

## Open Questions

无。9 个文件已逐文件实证分类，行尾与插入点已实测，无待确认项。

## Architecture Principles Compliance

本 change 为纯 spec 文档结构修复，无 Java 代码改动，逐条对照 `openspec/architecture-principles.md`：

| # | 检查项 | 判定 |
|---|---|---|
| 1-7 | SOLID（SRP / OCP / LSP / DIP / ISP / LoD / CARP） | 不涉及（无类型设计） |
| 8 (A1) | `BattleSession` 只做门禁与 facade | 不涉及（未改代码） |
| 9 (A2) | 进程级单例只由 Spring 持有 | 不涉及 |
| 10 (A3) | 异步走 VirtualExecutors | 不涉及 |
| 11 (A4) | Nacos 唯一服务发现 | 不涉及 |
| 12 (A5) | 路由按 `(namespace, msgId)` 唯一归属 | 不涉及 |
| 13 (A6) | 完整复刻 C++ 语义、不留死代码 | 不涉及 C++ 语义；本 change 无代码，不引入死代码 |
| 14 (A7) | 对外 GUID 与内部索引分离 | 不涉及 |
| 15 (A8) | 线格式冻结 | 不涉及 |
| 16 (A9) | 外部源码只读 | 遵守：未读改 `cpp_lastwar` / `unity_lastwar` |

补充：新增约束与 `.codebuddy/rules/` 不冲突；`openspec validate --specs` 是本约束的强制执行点，符合本仓库「规范须挂执行点」的要求。

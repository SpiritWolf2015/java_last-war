## Why

`openspec/architecture-principles.md` 虽然自称“所有新增代码、重构和代码评审均应参照”，
但自 2026-06-12 一次性创建后再未更新，且**没有任何流程真正读它**：

- 全库 grep `architecture-principles` 只有 `CODEBUDDY.md:221` 与 `README.md:319` 两处软引用；
- `.codebuddy/workflows/` 三个 workflow（porting-survey / porting-implement / change-review）的
  prompt 与四个评审维度均未提及；
- `.codebuddy/agents/` 七个角色定义未提及；
- `openspec/config.yaml` 的 `context` / `rules` 整段是注释模板，
  所以 `openspec instructions` 输出的 `context` 为空、`rules` 为 null。

实际后果是设计与评审都不检查架构质量：2026-10 月的十几个 change 里 `SRP` / `SOLID` / `单一职责`
零提及；评审只查 `.codebuddy/rules/` 的红线，新增上帝类、高层 `new` 具体实现、
多层 getter 链穿透都不会产生 finding。

同时存在**规则双轨**：`.codebuddy/rules/` 是真门禁但只覆盖几条具体红线，
架构原则文档覆盖通用设计却无人执行，两者语义还重叠（SRP ↔ BattleSession 拆分规则、
DIP ↔ 禁手写单例规则）。

## What Changes

- **补充原则文档**：新增「8. 项目级架构约束（A1-A9）」章节与「项目级约束检查清单（8-16）」，
  把已定型的架构决策上升为原则层——BattleSession 角色边界、Spring 单例、VirtualExecutors、
  Nacos 无本地兜底、路由按 `(namespace, msgId)` 唯一归属、完整移植不照抄死代码、
  对外 GUID 与内部索引分离、线格式冻结、外部源码只读；并声明 A4 / A5 / A9 为绝对红线。
- **接入设计阶段**：填写 `openspec/config.yaml` 的 `context` 与 `rules`，
  使 `openspec propose` / `apply` 生成 proposal / design / tasks 时自动带上架构约束。
- **接入评审阶段**：新增 `.codebuddy/agents/architecture-reviewer.md`，
  并在 `.codebuddy/workflows/change-review.js` 增加 `architecture-principles` 维度，
  复用既有的对抗验证链路（每个 finding 先过 verify 才汇总）。
- **同步文档**：`CODEBUDDY.md` 的“设计原则”小节改为说明三个强制执行点。

不涉及运行时代码，无需 `mvn` 构建与测试。

## Capabilities

### New Capabilities
- `architecture-principle-enforcement`：架构原则在设计（propose / apply）与评审（change-review）
  两个环节的强制注入与逐条判定。

### Modified Capabilities
无。本次不改动任何既有 spec 的需求，只增加流程约束。

## Impact

- `openspec/architecture-principles.md`、`openspec/config.yaml`、`CODEBUDDY.md`；
- 新增 `.codebuddy/agents/architecture-reviewer.md`；
- 修改 `.codebuddy/workflows/change-review.js`（评审维度 4 → 5）。
- 评审耗时增加一个维度；design.md 被要求多写一节「Architecture Principles Compliance」。
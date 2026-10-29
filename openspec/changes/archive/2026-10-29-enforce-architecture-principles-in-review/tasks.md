## 1. 原则文档补充项目级约束

- [x] 1.1 在 `openspec/architecture-principles.md` 新增「8. 项目级架构约束（A1-A9）」章节
- [x] 1.2 扩展「代码评审检查清单」，增加项目级约束检查项 8-16
- [x] 1.3 在头部声明三个强制执行点，并说明与 `.codebuddy/rules/` 的层级关系
- [x] 1.4 更新「原则应用优先级」，声明 A4 / A5 / A9 为绝对红线

## 2. 接入设计阶段

- [x] 2.1 填写 `openspec/config.yaml` 的 `context`（项目事实 + 必读文档）
- [x] 2.2 填写 `rules` 的 proposal / design / specs / tasks 四类约束，含冒号的条目用块标量 `>-`
- [x] 2.3 实测 `openspec instructions design|proposal --json` 输出含非空 context 与 rules

## 3. 接入评审阶段

- [x] 3.1 新增 `.codebuddy/agents/architecture-reviewer.md`（检查表 1-16 + 输出格式 + 判定尺度）
- [x] 3.2 在 `.codebuddy/workflows/change-review.js` 的 `DIMENSIONS` 增加 `architecture-principles` 维度
- [x] 3.3 语法校验：包裹成函数后 `node --check` 通过（文件是 ESM 片段，顶层 return 不能直接 check）

## 4. 文档同步与验证

- [x] 4.1 更新 `CODEBUDDY.md` 的“设计原则”小节，说明三个强制执行点
- [x] 4.2 `openspec validate --changes` 通过
- [x] 4.3 确认无运行时代码改动（`git status` 仅文档 / 配置 / workflow / agent）
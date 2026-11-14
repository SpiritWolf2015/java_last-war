## Why

`openspec/config.yaml` 的 `rules.tasks` 此前只约束「任务须点名文件与落点目录」「不得违反 A1-A9」「包含定向验证步骤」「不得要求移除 Spring Boot 启动壳能力」，没有约束**规格场景与测试的对应关系**、**测试本身是否有效**、以及**验证结果留下什么证据**。

由此产生的实际风险，在评估 SDD+TDD 工作流时被明确：AI 一次改几十个文件，测试全绿，却说不清哪条需求做到了、哪些测试是后补的。项目既往复盘也记录过同类事故——`align-cpp-recreate-match-on-orphan` 的 tasks.md 2.1 已勾选「建战入口写 battleType」，但生产入口根本没改、全库 `grep setBattleType` 零命中，而单测仍全绿（测试绕开生产入口直接改模型字段）。即「清单勾选 ≠ 代码落地」叠加「假绿测试」。

评估结论是不引入 Superpowers / 第二份计划清单 / 全盘 RED-first（会重新引入作者实测的「两份清单不自动同步，六项任务一项没勾」，且移植场景下正确性判据是只读 C++ 原件而非测试断言），只把三件低成本机制落到既有 `rules.tasks` 执行点上：需求↔测试可追溯、反向验红、验证证据锚点。

规则改动已于本地 commit `8c86c066` 落地并验证，本 change 为**事后补档**，使该决策、落点与验证过程可追溯。

## What Changes

- **A 追踪链**：新增 `rules.tasks` 条目，要求每个 `#### Scenario:` 映射到 tasks.md 的验收项/测试任务，并规定对应测试类或方法携带同一引用（名称或短注释）。
- **B 反向验红**：新增条目，要求新增/修改语义锁测试须写明改坏哪处生产代码后必须 FAIL，并引用项目既有先例 `fix-objguid-sign-bit-overflow` task 4.3。
- **C 证据锚点**：**改写**原有 verification 条目（不新增，避免重复约束），把验证项从「通过」升级为记录命令 / 退出码 / 用例数 / commit hash；全量测试与定向测试须基于同一次提交；不可测项留白并注明原因。

`rules.tasks` 是 artifact-specific 规则，由 `openspec instructions tasks --change <name> --json` 注入到 tasks.md 生成过程，再经 apply 读取 tasks.md 传导到实现阶段——已实测确认注入生效，不是写死的文档。

## Capabilities

### New Capabilities
- `task-artifact-verification-rules`：tasks.md 产物须满足的场景可追溯性、测试有效性与验证证据要求。

### Modified Capabilities
无。既有 `architecture-principle-enforcement` 描述的是架构约束注入，与本次三条规定主题不同，不改写其 requirement。

## Impact

- 仅 `openspec/config.yaml` 的 `rules.tasks`：4 条 → 6 条（16 增 2 删，纯 LF 行尾不变）。
- 不改动任何 Java 源码、测试、workflow、agent 或 `.codebuddy/rules/`。
- 不引入 Superpowers / SDFlow / 第二份计划清单；不改变分批提交与本地 commit 不 push 的既有约定。
- 规则只对**此后生成或重新生成的 tasks.md** 生效，存量活动 change 的 tasks.md 不自动补齐。
- 不涉及运行时代码，无需 `mvn` 构建与测试；纯工作流配置改动，无 C++ 语义变更。

# Proposal

## Why

战斗内四层（`InBattle*`）已具备调用级单向约束、`check_layer_hygiene.py` 的 J6/J7
（实体间只存主键、service 禁实体 setter、状态变更走 dao 具名更新入口）、
`BattleLayerContractTest` 的贫血与跨层判据，以及 `check_all.py` 第 11 步硬门禁。
进程级（`Process*`）目前只有 `CommonLayerContractTest` / `ProcessLayerContractTest`
的**类型级**单向（字段 / 构造参数 / 方法签名按 rank 判定）与三族通用的 J1~J4 / J10，
缺少调用级「ctrl → service → dao」与「pojo 只允许由 dao 访问」的同等强度约束。

实测（2026-12-26）：`ProcessController` 9 / `ProcessService` 81 / `ProcessDao` 48 /
`ProcessPojo` 13；9 个 controller 中 8 个启动壳直接引用 48 处 dao 类型；
7 类 ProcessPojo 被 22 处 service 引用；2 个 pojo 仍有手写方法。
`ProcessDao` 已有 `findById` / `save` / `update` / `deleteById` / `findByPlayerId`
等具名入口雏形，但 controller/service 仍可直接读写 pojo 状态，访问模式未收敛成类 DB 的
增删改查形态。

## What Changes

- **建立进程级调用级单向与 pojo 访问收口的 CI 硬门禁**：新增静态判据脚本（存量销项后转纯全量硬门禁），
  接入 `check_all.py` 新步骤，配源码语义锁与具名真红自测。
- **pojo 只允许由 dao 访问，状态变更经具名 CRUD 入口**：controller/service 源码
  SHALL NOT 对 ProcessPojo 类型接收者调用 setter / 状态变更方法；dao 提供按主键的
  具名增删改查入口，SHALL NOT 接受函数式参数 / lambda（A10）。
- **pojo 贫血**：ProcessPojo SHALL 用 Lombok 生成访问器，源码只保留字段、构造器与注解，
  SHALL NOT 声明手写方法。
- **逐批改造存量访问点**：按模块分批把直接 POJO 访问收口到 dao 具名 CRUD 入口，
  基线按 STALE 逐批销项至零，最终转为纯全量硬门禁。
- **执行点注入**：`openspec/config.yaml` 的 context / design / tasks rules、
  `.codebuddy/workflows/change-review.js` 的评审维度、四个 agent 检查表、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2 与
  `openspec/architecture-principles.md` 检查项。

## Capabilities

### Modified Capabilities

- `process-layer-contract`：新增「进程级调用级单向与类 DB 增删改查访问模式」Requirement
  与 Scenario，既有 Requirement 文字不变。

## Impact

- 代码：8 个模块 `src/main/java` 的 Process* 实现类、新增判据脚本与基线、
  新增源码语义锁、约 19 个测试文件的计数断言（若判据复用既有语义锁则按其体量）。
- 门禁：`check_all.py` 由 14 步扩为 15 步；第 11 步 J1~J4 / J10、第 4 步 283 点、
  第 13 步 8 条 `<calls>=10`、第 14 步 `refs=155` 不变。
- 架构原则：触及 **A2**（依赖方向 / DIP）、**A6**（不引入 Java 自造兜底）、
  **A10**（一文件一主体、禁 lambda / 匿名类 / 任何 switch）。
- 有意偏离：controller 作为手写启动壳在**装配期**显式构造并注入 dao 属目标态
  「读配置 → 显式装配 → 启动 → 关闭」（CODEBUDDY.md 与 `check_di_contract_coverage.py`
  的 ASSEMBLY_FILE_MARKERS 豁免），判据 SHALL 只禁**运行期业务方法调用**，
  SHALL NOT 把装配期构造误判为越层；理由见 design.md D1。
- 文档：纯 Java 架构门禁与 CI 判据收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-26）

- 纯 Java 架构门禁与 CI 判据收尾，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- pojo 手写方法删除与零调用点 `getOrCompute` 删除属 `JVM热更友好编码规范` P1 结构变更，发布 SHALL 走停服更新、不作 hotfix patch。
- 最终回归：`check_all.py` 全 15 步 exit=0（第 4 步 283 点 / 第 13 步 8 条 `<calls>=10` / 第 14 步 `refs=155` / 第 15 步 `mode=full`）、`./mvnw -q test` 全库通过、`openspec validate --strict` 通过、5 个 `.proto` 与只读外部源码零改动。
- `process-layer-contract` delta 已同步主 spec（新增「进程级四层 SHALL 具备调用级单向与类 DB 增删改查访问模式」Requirement 与 S6 Scenario），`openspec validate --specs` 207 项通过。
- 存量 4 处违规（3 个 pojo 贫血 / 1 个 dao 函数式入口）逐批销项至零，基线文件删除，判据转纯全量硬门禁；装配期构造/注入与框架命令通道骨架按规则 4.2.1 两个具名例外处理。

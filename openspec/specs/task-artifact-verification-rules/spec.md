# task-artifact-verification-rules Specification

## Purpose
保证 `openspec/config.yaml` 的 `rules.tasks` 在生成 tasks.md 时强制三条约束：规格场景到测试的可追溯链、语义锁测试的反向验红说明、以及验证项的证据锚点，使「哪条需求做到了、测试是否真在测、基于哪个版本验证」无需依赖人工猜测。

## Requirements

### Requirement: tasks.md SHALL 建立规格场景到测试的追踪链
`openspec/config.yaml` 的 `rules.tasks` SHALL 要求 spec delta 中每个 `#### Scenario:` 映射到 tasks.md 里具名的验收项或测试任务（以场景编号或需求标题引用），并 SHALL 要求对应测试类或测试方法在名称或短注释中携带同一引用；场景无测试、测试无场景均 SHALL 判为缺陷。

#### Scenario: 生成 tasks 时注入追踪链规则
- **WHEN** 执行 `openspec instructions tasks --change <任意 change> --json`
- **THEN** 输出 `rules` 数组 SHALL 含要求场景映射到具名验收项或测试任务的条目

#### Scenario: 场景与测试可双向追溯
- **WHEN** 审查某个 change 的 tasks.md 与测试代码
- **THEN** 每条需求 SHALL 能沿「需求 -> 场景 -> 测试」定位到具体用例，SHALL NOT 依赖人工猜测

### Requirement: 语义锁测试任务 SHALL 写明反向验红方式
`openspec/config.yaml` 的 `rules.tasks` SHALL 要求每个新增或修改语义锁测试的任务写明如何验证该测试确实为红：点名要改坏的确切生产代码行或行为，并要求改坏后测试 SHALL FAIL；在旧的或已损坏行为上同样通过的测试 SHALL NOT 被视为有效。

#### Scenario: 生成 tasks 时注入验红规则
- **WHEN** 执行 `openspec instructions tasks --change <任意 change> --json`
- **THEN** 输出 `rules` 数组 SHALL 含要求写明反向验红方式的条目，并 SHALL 指向既有先例 `fix-objguid-sign-bit-overflow` task 4.3

#### Scenario: 假绿测试不被接受
- **WHEN** 某测试在生产实现被改回旧行为后仍通过
- **THEN** 该测试 SHALL NOT 被计入「语义已锁住」，须补断言后复验

### Requirement: 验证项 SHALL 记录证据锚点而非仅标记通过
`openspec/config.yaml` 的 `rules.tasks` SHALL 要求验证任务在勾选时记录确切命令（前置 export JDK 25）、退出码、用例数与被测代码树的 commit hash，而非仅写「通过」；全量 `mvn test` SHALL 与定向测试基于同一次提交；不可测项 SHALL 保持未勾选并写明原因，SHALL NOT 宣称全覆盖。

#### Scenario: 生成 tasks 时注入证据锚点规则
- **WHEN** 执行 `openspec instructions tasks --change <任意 change> --json`
- **THEN** 输出 `rules` 数组 SHALL 含要求记录命令、退出码、用例数与 commit hash 的条目
- **AND THEN** 该条目中的 JDK 版本口径 SHALL 为 25，SHALL NOT 残留 21

#### Scenario: 验证基于同一次提交
- **WHEN** 某 change 同时跑了定向测试与全量测试
- **THEN** 两类结果 SHALL 来自同一 commit 的代码树，SHALL NOT 出现旧代码单测与新代码集成测试拼成「全部通过」

#### Scenario: 不可测项留白
- **WHEN** 某验收项依赖真机或客户端实测等自动化无法覆盖的环境
- **THEN** 该项 SHALL 保持未勾选并注明原因，交人工处理

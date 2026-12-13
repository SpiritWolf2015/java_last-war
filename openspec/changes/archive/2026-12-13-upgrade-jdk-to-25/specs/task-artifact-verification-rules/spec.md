## MODIFIED Requirements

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

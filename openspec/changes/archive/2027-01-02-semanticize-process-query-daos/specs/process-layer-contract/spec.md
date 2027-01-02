# Spec Delta

## ADDED Requirements

### Requirement: 进程级 dao 具名入口 SHALL 为语句式命名

声明 `ProcessDao` 的类其 `public` 方法名 SHALL 以 `query` / `update` / `insert` /
`delete` / `create` 开头；构造器、私有辅助方法与接口声明不纳入判定面。
判据 SHALL NOT 检查方法体或 `InBattleDao` / `TcpSessionDao` 的构造入口。
由 `scripts/ci/check_dao_statement_naming.py`（`check_all.py` 第 20 步）以纯全量硬门禁
强制：无基线文件、无基线读取、无销项分支，形态由 `DaoStatementNamingContractTest`
与 `--self-test` 具名真红共同锁定。

#### Scenario: S28 语句式命名 SHALL 可回归

- **WHEN** 运行第 20 步门禁并制造一处 `getXxx(pojo)` 形态的 `ProcessDao` 方法
- **THEN** 门禁 SHALL 报 `VIOLATION` 并以非零码阻断，`STATEMENT_NAMING_TRUE_RED` 具名真红用例 SHALL 通过

#### Scenario: S29 语句式入口形态 SHALL 无基线

- **WHEN** 人为回添基线文件或基线读取分支
- **THEN** 第 20 步与 `DaoStatementNamingContractTest` SHALL 同时 FAIL，恢复后 GREEN

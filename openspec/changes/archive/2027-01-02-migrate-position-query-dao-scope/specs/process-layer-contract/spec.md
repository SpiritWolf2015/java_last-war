# Spec Delta

## MODIFIED Requirements

### Requirement: 进程级 dao 具名入口 SHALL 为语句式命名

具名入口承载类（`/process/dao/` 下声明 `ProcessDao` 的类，以及由
`MIGRATED_QUERY_DAOS` 有限具名登记的、已迁移到 `battle/world/` 且声明
`InBattleDao` 的承载者）其 `public` 方法名 SHALL 以 `query` / `update` /
`insert` / `delete` / `create` 开头；构造器、私有辅助方法与接口声明不纳入判定面。
判据 SHALL NOT 检查方法体。由 `scripts/ci/check_dao_statement_naming.py`
（`check_all.py` 第 20 步）以纯全量硬门禁强制：无基线文件、无基线读取、
无销项分支，形态由 `DaoStatementNamingContractTest` 与 `--self-test` 具名真红共同锁定。
`MIGRATED_QUERY_DAOS` SHALL 为有限具名集合，每批增补 SHALL 同步语义锁计数锁，
SHALL NOT 变成可扩充豁免清单。

#### Scenario: S28 语句式命名 SHALL 可回归

- **WHEN** 运行第 20 步门禁并制造一处 `getXxx(pojo)` 形态的承载者方法
- **THEN** 门禁 SHALL 报 `VIOLATION` 并以非零码阻断，`STATEMENT_NAMING_TRUE_RED` 具名真红用例 SHALL 通过

#### Scenario: S29 语句式入口形态 SHALL 无基线

- **WHEN** 人为回添基线文件或基线读取分支
- **THEN** 第 20 步与 `DaoStatementNamingContractTest` SHALL 同时 FAIL，恢复后 GREEN

#### Scenario: S30 迁移承载者 SHALL 仍在判据面内

- **WHEN** 已迁移到 `battle/world/` 的具名入口承载者出现非语句式方法名
- **THEN** 第 20 步 SHALL 报 `VIOLATION`，`MIGRATED_QUERY_DAOS` 真红用例 SHALL 通过

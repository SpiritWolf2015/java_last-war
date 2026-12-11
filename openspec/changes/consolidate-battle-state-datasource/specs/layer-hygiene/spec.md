# Spec Delta

## ADDED Requirements

### Requirement: 实体类 SHALL NOT 以字段持有其它实体类型（J6）

卫生门禁 SHALL 扫描声明实体身份角色接口或战斗内 pojo / dao 契约的类，检出以其它实体类型为类型的字段并报 J6 违规；跨实体引用 SHALL 只以基本类型主键表达。该判据 SHALL 为纯全量硬门禁，无基线、无登记豁免。

#### Scenario: 实体对象引用字段被拦截

- **WHEN** 一个实体类存在以另一实体类为类型的字段
- **THEN** `check_layer_hygiene.py --all` SHALL 报 J6 违规、给出文件路径与字段名并以非零码失败

#### Scenario: 改为主键后恢复绿灯

- **WHEN** 该字段改为基本类型主键且调用点改经数据源按主键解析
- **THEN** J6 SHALL 不再报该项，`--self-test` 与 `LayerHygieneContractTest` SHALL 保持绿灯

### Requirement: 业务侧 SHALL NOT 直接调用实体的状态写入方法（J7）

卫生门禁 SHALL 检出 controller / service 层源码里对实体实例的状态写入方法调用并报 J7 违规；`*Utils` 静态工具调用不是实体实例写，SHALL NOT 计入 J7；状态变更 SHALL 只经 dao 层以主键定位的具名更新入口。该判据 SHALL 为纯全量硬门禁，无基线、无登记豁免。

#### Scenario: 业务侧直接写实体被拦截

- **WHEN** service 层源码新增一处实体状态写入方法调用
- **THEN** `check_layer_hygiene.py --all` SHALL 报 J7 违规并以非零码失败

#### Scenario: 改用具名更新入口后恢复绿灯

- **WHEN** 该调用改为以主键调用 dao 层具名更新函数
- **THEN** J7 SHALL 不再报该项，且运行期状态变更结果 SHALL 与改动前一致

### Requirement: J6 与 J7 SHALL 接入既有纯全量硬门禁并具备真红自测

`scripts/ci/check_layer_hygiene.py` SHALL 在同一 `check_all.py` 步骤内执行 J6 / J7，`--self-test` SHALL 含两组真红断言锁定判据不被改空；`LayerHygieneContractTest` SHALL 锁定判据接线；规范条款 SHALL 同步落到规则文档、openspec config、change-review 工作流与评审 agent 检查表。

#### Scenario: 真红锁定 J6 与 J7

- **WHEN** 从脚本中删掉 J6 或 J7 的匹配判据
- **THEN** `--self-test` 对应用例 SHALL FAIL，逐字恢复后 SHALL 恢复 GREEN

#### Scenario: 无基线豁免

- **WHEN** 在任一 `src/main/java` 文件注入一个 J6 或 J7 违规
- **THEN** 门禁 SHALL 直接报 VIOLATION 并以非零码失败，SHALL NOT 存在可登记放行的基线文件

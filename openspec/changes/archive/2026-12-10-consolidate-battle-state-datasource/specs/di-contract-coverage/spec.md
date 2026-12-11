# Spec Delta

## MODIFIED Requirements

### Requirement: 手写 new DI 构造点 SHALL 按可枚举判据纳入且作用域 SHALL 按模块与包路径判定

`check_di_contract_coverage.py` SHALL 从显式装配类里的 `new Xxx(` 提取构造点，仅纳入项目内有源文件、以 `Service` / `Dao` / `Registry` / `Manager` / `Facade` / `Repository` / `Coordinator` / `Table` 结尾的业务对象，SHALL 排除 handler / task / POJO / 第三方 / JDK / 集合 / 生成类 / 纯接口 / 装配类自身；作用域 SHALL NOT 用裸 `/battle/` 子串，SHALL 按模块与包路径反推。

#### Scenario: S8 手写 new 构造点 SHALL 被捕获且作用域不误判

- **WHEN** 迷你仓库里装配类 `new` 出一个业务 Service 或业务 Table，类型源文件在 `central-server/.../battle/` 业务域包，跑门禁自测
- **THEN** 该类型 SHALL 被捕获为 DI 构造点、作用域 SHALL 判为 `process`（非 `battle`），未声明契约时 SHALL 报 `MISSING`

#### Scenario: S9 非 DI 对象 SHALL NOT 被纳入构造点

- **WHEN** 装配类里 `new` 出 `*Handler` / `*Task` / POJO / 第三方 / JDK 对象
- **THEN** 它们 SHALL NOT 进入构造点集合，门禁 SHALL NOT 因这些对象报违规

#### Scenario: S10 门禁自身 SHALL 有可回归自测且 STALE 销项生效

- **WHEN** 跑门禁 `--self-test`（手写 new 捕获 / scope 不误判 / STALE 销项三个 CASE），并向 allowlist 注入已合规条目
- **THEN** 自测 SHALL 全绿，注入的条目 SHALL 报 `STALE` 且 exit 1，恢复后 SHALL exit 0

#### Scenario: S11 表类构造点 SHALL 被捕获且作用域与契约匹配

- **WHEN** 战斗装配类 `new` 出一个 `*Table` 对象且该表未声明任何作用域契约
- **THEN** 门禁 SHALL 把它计为 DI 构造点并报 `MISSING`；补齐战斗内 dao 层契约后 SHALL 通过且作用域 SHALL 判为战斗内

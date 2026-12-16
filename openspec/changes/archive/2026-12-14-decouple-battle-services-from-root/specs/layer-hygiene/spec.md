# Spec Delta

## Purpose
把「战斗内子域不得反向依赖战斗根对象」固化为可判定的行为契约并接入既有四层卫生门禁，使声明 `InBattle*` 契约的类 SHALL 经编译期 DI 图注入实际依赖、SHALL NOT 注入 `BattleSession` 后经 accessor 转发；新增违规在提交前即被拦截，存量由只减不增基线逐批销项。

## ADDED Requirements

### Requirement: 声明 InBattle 四层契约的类 SHALL NOT 以字段持有 BattleSession 根对象
卫生门禁 SHALL 沿 `extends` 链判定直接声明的 `InBattleController` / `InBattleService` / `InBattleDao` / `InBattlePojo` 契约，检出以 `BattleSession` 为类型的类体字段并报 J9 违规，SHALL 给出文件路径与字段名；判据只按契约族判定，SHALL NOT 按包路径提供可扩充豁免清单，`Process*` / `TcpSession*` 作用域与方法参数 / 局部变量 SHALL NOT 被误判。战斗内 service / dao 之间 SHALL 经编译期 DI 图注入子域服务或只读窄接口，SHALL NOT 经根对象 accessor 取子服务。

#### Scenario: S1 契约类持有根对象字段被拦截，作用域与局部变量放行
- **WHEN** 运行 `check_layer_hygiene.py --all` 扫描 8 个模块 `src/main/java`，一个 `InBattleService` 类存在 `private final BattleSession battleSession;` 字段；同时在 `ProcessService` 类、无契约类、只有 `BattleSession` 局部变量的方法里注入同类形态
- **THEN** 前者 SHALL 报 `VIOLATION J9` 并以非零码失败，后者 SHALL NOT 报 J9；继承基类契约的子类持有该字段 SHALL 同样报 J9
- **AND THEN** 删掉门禁里的 J9 判据 SHALL 令 `--self-test` 的 `J9_ROOT_FIELD_TRUE_RED` 与 `LayerHygieneContractTest` 的 S7 源码锁 FAIL，逐字恢复后 GREEN

### Requirement: J9 存量 SHALL 由只减不增临时基线逐批销项，新增违规 SHALL 直接阻断
`scripts/ci/layer_hygiene_j9_allowlist.txt` SHALL 以 `fields=N` 逐文件登记存量的 `BattleSession` 字段数；只有已登记且当前字段数 SHALL NOT 超过 N 的条目 SHALL 放行，条目已无 J9 命中 SHALL 报 `STALE` 并以非零码失败。未登记的新违规、字段数回升、或与 J1~J4 / J6 / J7 / J8 硬判据叠加 SHALL 直接报 `VIOLATION`，SHALL NOT 通过追加条目或抬高 `fields=N` 放行；基线条目只减不增，随解耦批次销项至 0。J8 的纯全量硬门禁无基线形态 SHALL NOT 被本基线改变。

#### Scenario: S2 基线只减不增、STALE 销项与硬判据叠加
- **WHEN** 对已登记条目制造字段数回升、制造一条已无 J9 命中的条目、把新违规追加进基线、或让 J9 与 J1 同时命中同一文件
- **THEN** 前三者 SHALL 分别报 `VIOLATION` / `STALE` / `VIOLATION`，后者 SHALL 报 `VIOLATION` 且不被基线放行
- **AND THEN** `--self-test` 的 `J9_UNDECLARED_TRUE_RED` / `J9_FIELD_COUNT_GROWTH_TRUE_RED` / `J9_STALE_TRUE_RED` / `J9_HARD_COMBO_TRUE_RED` 具名真红 SHALL 覆盖这四类判据

### Requirement: J9 SHALL 接入既有第 11 步门禁并具备真红自测与源码锁
`check_all.py` 第 11 步 SHALL 继续执行 `check_layer_hygiene.py`，脚本 SHALL 提供 `--self-test` 十五组真红并在主流程前运行；规范条款 SHALL 同步落到 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2、`openspec/config.yaml` 的 context / design rules、`.codebuddy/workflows/change-review.js` 评审维度、四个评审 / 实施 agent 检查表、`openspec/architecture-principles.md` 检查项 19 与 `LayerHygieneContractTest` 源码锁，SHALL NOT 只留在规范文档里。

#### Scenario: S3 注入点缺失 SHALL 被检出
- **WHEN** 移除 `config.yaml` 的 J9 注入、删掉 `check_all.py` 第 11 步、删掉规则文档 4.1.2 的 J9 条款或删掉语义锁的 S7 断言
- **THEN** SHALL 分别报注入点缺失 / 步骤缺失 / 源码锁失败并 FAIL
- **AND THEN** `openspec validate --changes` 与 `openspec validate --specs` SHALL 通过，全套 `check_all.py` 13 步 SHALL ALL CHECKS PASSED

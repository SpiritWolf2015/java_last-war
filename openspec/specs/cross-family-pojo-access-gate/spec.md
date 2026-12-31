# cross-family-pojo-access-gate Specification

## Purpose

约定三族交叉 pojo 所有权门禁的可判定性：X1（dao 方法返回 pojo）/ X2（上层同族写或构造 pojo）/ X3（上层跨族碰 pojo）由全库词法扫描检出，存量以只减不增基线逐批销项。

## Requirements

### Requirement: 跨族 pojo 所有权门禁 SHALL 可判定并逐批销项

`check_cross_family_pojo_access.py` SHALL 按 implements 识别三族十二个契约并检出 X1（dao 方法返回 pojo）、X2（上层同族写或构造 pojo）、X3（上层跨族碰 pojo）；存量 SHALL 由只减不增基线登记，未登记违规 / 调用数增加 / STALE 均 SHALL 阻断，SHALL NOT 追加新违规文件放行。

#### Scenario: S11 门禁判据 SHALL 具名真红

- **WHEN** 运行 `--self-test` 并人为制造 X1/X2/X3 违规或抬高基线计数
- **THEN** 具名真红用例 SHALL 检出且基线一致性用例 SHALL 报违规，恢复后 GREEN

### Requirement: X1 SHALL 只检 dao 对外方法的异族 pojo 返回

`check_cross_family_pojo_access.py` 的 X1 判据 SHALL 只统计 dao 的 public / protected 方法签名，且只统计返回异族 pojo 类型的情形；private 内部辅助方法与同族 dao 数据源形态 SHALL 判为合法，SHALL NOT 为过门禁破坏 InBattle 数据源架构；判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S13 X1 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造异族返回、同族返回、private 辅助三类样本
- **THEN** 仅异族返回 SHALL 报 X1，另两类 SHALL 为 GREEN

### Requirement: X2 SHALL 只检上层对本族 pojo 的写入

`check_cross_family_pojo_access.py` 的 X2 判据 SHALL 只统计 controller / service 中「类级字段持有本族 pojo」「`new` 本族 pojo」「对本族 pojo 接收者调用状态变更方法」三类形态；方法内局部变量声明作为同族只读 getter 数据流 SHALL 判为合法，但局部变量接收者的状态变更调用 SHALL 仍报 X2；dao 的具名工厂 / 更新入口 SHALL 是上层写入的唯一合规落点，判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S14 X2 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造局部只读声明、局部变量状态变更、类级字段、`new` 四类样本
- **THEN** 仅局部只读声明 SHALL 为 GREEN，其余三类 SHALL 报 X2

### Requirement: X2 类级字段 SHALL 按 FQN 解析并豁免 enum

`check_cross_family_pojo_access.py` 的 X2 类级字段判据 SHALL 按宿主文件的 import 或同包关系解析字段类型的全限定名，仅当该全限定名与登记的 pojo 契约类一致时计入；同包同名但无契约的类 SHALL NOT 误判；声明 pojo 契约的 enum 类型字段 SHALL 豁免（与 P3 / T3 的「非 enum」口径一致）；`new` 本族 pojo 与状态变更调用口径 SHALL NOT 改变，判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S15 X2 字段口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造 enum 字段、同包同名非契约类字段、import 的 pojo 字段三类样本
- **THEN** 仅 import 的 pojo 字段 SHALL 报 X2，另两类 SHALL 为 GREEN

### Requirement: @BattleScope 运行态 pojo SHALL 由 dao 独占并经具名入口访问

由 `BattleContextModule` / `@BindsInstance` 等编译期图提供的 @BattleScope 运行态 pojo，SHALL 由 `@BattleScope` 的 `InBattleDao` 承载者持有；controller / service SHALL 经 dao 的具名`query*` / `update*` 入口访问，SHALL NOT 以类级字段持有 pojo 实例；启动期只读快照 SHALL 由 dao具名入口返回不可变容器（J10 `readonly-snapshot` 形态）；SHALL NOT 靠改契约声明、移包或换字段类型绕过。

#### Scenario: S16 图注入运行态 SHALL 可回归

- **WHEN** 扫描 `BattleRuntimeState` / `BattleSeed` / `NavMapSnapshot` 的宿主类
- **THEN** 三族 controller / service 源码 SHALL 无这些 pojo 的类级字段，状态读写 SHALL 只出现在 dao 具名入口或装配期发布点

### Requirement: X3 SHALL 只统计 pojo 上真实存在的方法

`check_cross_family_pojo_access.py` 的 X3 判据 SHALL 只在接收者类型为异族 pojo 且被调用方法名在该 pojo 或其继承链上真实存在时计入；Lombok 生成的访问器 SHALL 由字段与注解静态推导，`declared_vars` 全文件变量名覆盖造成的词法误报 SHALL NOT 计入；判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S17 X3 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造「异族 pojo 变量调用不存在的方法」与「调用真实方法」两类样本
- **THEN** 仅后者 SHALL 报 X3

### Requirement: X3 存量 SHALL 按批次销项到 dao 具名入口

M1-4~M1-6 处理的 X3 文件 SHALL 把跨族 pojo 调用与 `new` 异族 pojo 替换为 dao 具名入口，SHALL NOT 改判据口径或新增判据例外；对应只减不增基线条目 SHALL 销项。

#### Scenario: S18 后 4 个大文件 SHALL 可回归

- **WHEN** 扫描 `BattleUnitMovementService` / `DamageService` / `AiBehaviorService` / `NpcService`
- **THEN** 这些源码 SHALL 无 X3 违规，基线对应条目 SHALL 已销项

### Requirement: X3 存量 SHALL 由 M1-6 全部销项

M1-6 处理的其余 14 个 X3 文件 SHALL 把跨族 pojo 调用与 `new` 异族 pojo 替换为 dao 具名入口，SHALL NOT 改判据口径或新增判据例外；`cross_family_pojo_access_allowlist.txt` 的 X3 条目 SHALL 销至零。

#### Scenario: S19 X3 存量 SHALL 可回归

- **WHEN** 运行第 17 步门禁
- **THEN** 全库 X1 / X2 / X3 违规数 SHALL 为 0

### Requirement: 第 17 步 SHALL 为纯全量硬门禁

`check_cross_family_pojo_access.py` SHALL 以 `mode=full` 运行，SHALL NOT 读取基线文件、SHALL NOT 提供 STALE 销项分支；任何 X1 / X2 / X3 违规 SHALL 直接报 `VIOLATION` 并以非零码阻断；`cross_family_pojo_access_allowlist.txt` SHALL 已删除，形态由 `CrossFamilyPojoAccessContractTest` 锁定。

#### Scenario: S20 纯全量硬门禁 SHALL 可回归

- **WHEN** 人为回添一处 X3 违规或基线文件
- **THEN** 第 17 步与语义锁 SHALL 同时 FAIL

### Requirement: 契约对齐前 SHALL 先按 dao 具名入口预收口异族调用

`Process*` / `InBattle*` pojo 的跨族方法调用 SHALL 经 `Process*QueryDao` /
`Process*WriteDao` 的静态具名入口收口，上层 controller/service 源码 SHALL NOT
出现 pojo 接收者的方法调用；dao 创建入口所属契约族 SHALL 与 pojo 契约族一致，
SHALL NOT 出现 dao 对外方法返回异族 pojo。契约作用域对齐 SHALL 在
第 17 步零违规的可达路径就绪后方可执行。

#### Scenario: S21 预收口 SHALL 可回归

- **WHEN** 把任一已收口调用改回 `pojo.getXxx()`，或把工厂入口放回
  与 pojo 异族的 dao
- **THEN** 第 17 步 SHALL 报 X3 / X1 并 FAIL，dao 具名入口恢复后 GREEN
- **AND THEN** 临时把待对齐 pojo 改为目标契约族时第 17 步 SHALL 仍零违规，
  其余 17 步门禁与全库测试 SHALL 保持绿

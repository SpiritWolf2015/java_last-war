# Spec Delta

## MODIFIED Requirements

### Requirement: X3 SHALL 只统计 pojo 上真实存在的方法

`check_cross_family_pojo_access.py` 的 X3 判据 SHALL 按方法 / 作用域建立变量名到类型的映射，
只在接收者类型为异族 pojo 且被调用方法名在该 pojo 或其继承链上真实存在时计入；
Lombok 生成的访问器 SHALL 由字段与注解静态推导，同名变量跨方法类型污染造成的词法误报与漏报
SHALL NOT 出现；判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S17 X3 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造「异族 pojo 变量调用不存在的方法」「调用真实方法」「同名变量在另一方法被覆盖为无关类型」三类样本
- **THEN** 仅第二类 SHALL 报 X3，第三类 SHALL 仍按该变量在其所属方法内的声明类型判定

### Requirement: 第 17 步 SHALL 为纯全量硬门禁

判据修复期内第 17 步 SHALL 以只减不增基线登记修复后暴露的存量，未登记违规、调用数增加与
`STALE` 均 SHALL 阻断，SHALL NOT 追加新违规文件放行；存量销项至零后 SHALL 删除基线并转纯全量
硬门禁（`mode=full`、无基线读取、无销项分支），任何 X1 / X2 / X3 违规 SHALL 直接报
`VIOLATION` 并以非零码阻断；形态由 `CrossFamilyPojoAccessContractTest` 与具名真红共同锁定。

#### Scenario: S20 纯全量硬门禁 SHALL 可回归

- **WHEN** 存量清零后人为回添一处 X3 违规或基线文件，以及修复期内人为回添一处未登记违规
- **THEN** 两种情形下第 17 步与语义锁 SHALL 同时 FAIL，恢复后 GREEN

## ADDED Requirements

### Requirement: X3 接收者类型解析 SHALL NOT 受同名变量跨方法污染

门禁 SHALL 以方法体为边界解析局部变量与参数的声明类型，SHALL NOT 用全文件覆盖式变量表；
`return existing;` 等返回语句 SHALL NOT 被解析为字段声明。无法可靠解析的部位 SHALL 按保守
方向记为待人工复核，SHALL NOT 静默跳过。

#### Scenario: S22 同名变量污染 SHALL 具名真红

- **WHEN** 运行 `--self-test` 并制造「方法 A 内异族 pojo 变量调用真实 setter，方法 B 内同名变量出现 `return existing;`」的样本
- **THEN** 方法 A 的调用 SHALL 报 X3，`X3_VAR_SHADOW_TRUE_RED` 具名真红用例 SHALL 通过

#### Scenario: S23 返回语句误解析 SHALL 具名真红

- **WHEN** 运行 `--self-test` 并制造返回语句与真实字段声明两类样本
- **THEN** 返回语句 SHALL NOT 写入变量类型表，字段声明 SHALL 写入且仍被 X2 类级字段判据正常判定

### Requirement: Lombok 访问器推导 SHALL 覆盖泛型字段与 boolean 访问器

pojo 方法集合的静态推导 SHALL 覆盖带空格的泛型字段类型（`Map<Long, X>` / `List<X>`）
与 boolean `isXxx` 字段的 `isXxx` / `setXxx` 形态；推导不出的真实访问器 SHALL NOT
成为 X3 漏报理由。

#### Scenario: S24 泛型字段 getter SHALL 具名真红

- **WHEN** 运行 `--self-test` 并制造 `private Map<Long, Other> playerInfos` 的异族 pojo 与上层调用 `getPlayerInfos()` 的样本
- **THEN** 该调用 SHALL 报 X3，`X3_GENERIC_FIELD_GETTER_TRUE_RED` 具名真红用例 SHALL 通过

#### Scenario: S25 boolean 访问器 SHALL 具名真红

- **WHEN** 运行 `--self-test` 并制造 `private boolean inProgressInitialized` 的异族 pojo 与上层调用 `isInProgressInitialized()` 的样本
- **THEN** 该调用 SHALL 报 X3，`X3_BOOLEAN_IS_GETTER_TRUE_RED` 具名真红用例 SHALL 通过

### Requirement: 判据修复后暴露的跨族 pojo 存量 SHALL 重新登记并逐批收口

修复 X3 漏报后第 17 步真红的存量 SHALL 以只减不增基线登记并逐批收口到 dao 具名入口，
含进程级 service 的 `joinBattle` 老玩家分支对战斗内 pojo 的直接 setter / getter；
收口 SHALL NOT 改判据口径、SHALL NOT 靠改契约声明或移包绕过；
dao 透传首参形态的语义化改造 SHALL 单列后续子 change。

#### Scenario: S26 joinBattle 老玩家分支 SHALL 可回归

- **WHEN** 扫描 `scene-server/.../process/BattleService.java` 的 `joinBattle`
- **THEN** 该方法源码 SHALL 无战斗内 pojo 接收者的方法调用，状态读写 SHALL 只出现在 dao 具名入口，且第 17 步对应基线条目 SHALL 已销项

#### Scenario: S27 存量收口 SHALL 可回归

- **WHEN** 运行第 17 步门禁与 `--self-test`，并检查基线文件是否已删除
- **THEN** 全库 X1 / X2 / X3 违规数 SHALL 为 0，基线 SHALL 已删除，判据脚本 SHALL 回到 `mode=full`

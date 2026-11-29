# Spec Delta

## Purpose

把四层架构（controller / service / dao / pojo）从「声明即纳入」的被动门禁，补成覆盖静态常量位置、契约声明覆盖、类名后缀一致性、transient 有效性的可判定卫生规范，使 `Hero` 这类 POJO 不再混排静态常量与误导性修饰符，使 `HeroAiController` 这类游离业务类不再绕过 POJO 贫血判据。

## ADDED Requirements

### Requirement: 声明四层契约的类 SHALL NOT 承载 static final 静态常量，常量 SHALL 集中到各游戏逻辑模块的 XxxConsts 类

CI 形态门禁 SHALL 扫描全库 `src/main/java`，对声明任一 `InBattle*` / `Process*` / `TcpSession*` 契约的类，检出 `static final` 基本类型 / String 常量字段（Logger、LOGGER、serialVersionUID、数组、集合、泛型容器、类名以 Consts / Constants / Config 结尾者豁免），报 J1 违规；非契约类（含 XxxConsts 与 *Utils）不受此判据约束。常量迁移 SHALL 逐字保留值与 C++ 对齐注释，SHALL NOT 改变任何调用语义。

#### Scenario: POJO 里新增静态常量被拦截

- **WHEN** 在 `Hero`（`InBattlePojo`）里新增 `public static final int FOO = 1;`
- **THEN** `check_layer_hygiene.py --all` 报 J1 违规并给出文件路径与字段名
- **AND THEN** 把该常量移到 `HeroConsts` 后门禁恢复绿灯

#### Scenario: 常量迁移不改变语义

- **WHEN** 把 `Hero` 的 14 个常量迁入 `HeroConsts` 并把全部生产与测试调用点改为 `HeroConsts.Xxx`
- **THEN** 定向测试与全量 `mvn test` 通过，常量值与 C++ 对齐注释逐字不变

### Requirement: 按职责应声明四层契约的业务类 SHALL 声明且只声明一个契约，类名后缀 SHALL 与契约层次一致

CI 形态门禁 SHALL 检出类名带 Controller / Service / Dao / Pojo / Facade / Registry / Manager / Repository 后缀却未声明任何契约的类（J2），SHALL 检出后缀与所声明契约层次不一致的类（J3）；装配类、框架类、`*Utils` 与既有 `BattleSession` facade 按登记豁免。继承基类契约的子类 SHALL 视为已声明且 SHALL NOT 重复声明。新写代码即被拦，存量由临时基线登记并逐批销项。

#### Scenario: Controller 后缀的游离类被拦截

- **WHEN** 存在 `public class HeroAiController {`（无 `implements`）且带 27 个手写方法
- **THEN** 门禁报 J2 违规；若其声明 `InBattleService` 而名为 Controller，另报 J3 违规
- **AND THEN** 改名为 `HeroAiState`、声明 `InBattlePojo`、Lombok 化零手写方法后恢复绿灯

#### Scenario: 继承契约基类不重复声明

- **WHEN** `HeroRobotAiState extends HeroAiState` 且 `HeroAiState implements InBattlePojo`
- **THEN** 子类不显式声明契约，`everyTouchedClassDeclaresExactlyOneLayer` 计为恰好一个契约
- **AND THEN** `pojoClassesHoldNoHandwrittenMethods` 对子类同样要求零手写方法

### Requirement: 未实现 Serializable 的类 SHALL NOT 使用 transient 字段

CI 形态门禁 SHALL 检出未实现 `java.io.Serializable` / `Externalizable`（含继承链）的类上的任何 `transient` 字段（J4），报违规；无 Java 原生序列化路径时该修饰符无效果且误导读者。存量由临时基线登记，逐批删除并订正「不参与序列化」类注释。

#### Scenario: 无效 transient 被拦截

- **WHEN** `Hero` 继承链无任何类实现 Serializable，而 `private transient HeroAiState heroAi` 存在
- **THEN** 门禁报 J4 违规
- **AND THEN** 删除 `transient` 并订正字段注释后恢复绿灯

#### Scenario: 有序列化语义时放行

- **WHEN** 类实现 Serializable 且其字段标 transient
- **THEN** J4 不报该字段

### Requirement: 四项卫生判据 SHALL 由 CI 全量硬门禁强制执行并支持基线渐进销项

`scripts/ci/check_layer_hygiene.py` SHALL 接入 `check_all.py` 作为全量步骤（新写代码即合规），SHALL 提供 `--self-test` 七组十二断言真红锁定判据不被改空，SHALL 以 `layer_hygiene_allowlist.txt` 按「文件 + 判据子集」登记存量、对子集做多报 / 少报校验、对已修复条目报 STALE 并失败；基线条目 SHALL 只减不增，逐批销项到 0。规范条款 SHALL 同步落到规则文档、openspec config、change-review 工作流、实施 / 评审 agent 与架构原则五处执行点。

#### Scenario: 真红锁定判据

- **WHEN** 把 J1 的 `static final` 匹配从脚本中删掉
- **THEN** `--self-test` 的 J1 用例 FAIL，六点真红中的对应点 FAIL
- **AND THEN** 逐字恢复后门禁与测试恢复 GREEN

#### Scenario: STALE 强制销项

- **WHEN** 某登记文件已无任何命中的违规判据但仍在基线中
- **THEN** 脚本报 STALE 并以非零码失败
- **AND THEN** 从基线删除该条目后恢复绿灯

# layer-hygiene Specification

## Purpose

把四层架构（controller / service / dao / pojo）从「声明即纳入」的被动门禁，补成覆盖静态常量位置、契约声明覆盖、类名后缀一致性、transient 有效性的可判定卫生规范，使 `Hero` 这类 POJO 不再混排静态常量与误导性修饰符，使 `HeroAiController` 这类游离业务类不再绕过 POJO 贫血判据。

## Requirements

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

CI 形态门禁 SHALL 检出类名带 Controller / Service / Dao / Pojo / Facade / Registry / Manager / Repository 后缀却未声明任何契约的类（J2），SHALL 检出后缀与所声明契约层次不一致的类（J3）；装配类、框架类、`*Utils` 与既有 `BattleSession` facade 按登记豁免。继承基类契约的子类 SHALL 视为已声明且 SHALL NOT 重复声明。新写代码即被拦，存量已于治理 change 逐批清零，现无任何登记豁免。

#### Scenario: Controller 后缀的游离类被拦截

- **WHEN** 存在 `public class HeroAiController {`（无 `implements`）且带 27 个手写方法
- **THEN** 门禁报 J2 违规；若其声明 `InBattleService` 而名为 Controller，另报 J3 违规
- **AND THEN** 改名为 `HeroAiState`、声明 `InBattlePojo`、Lombok 化零手写方法后恢复绿灯

#### Scenario: 继承契约基类不重复声明

- **WHEN** `HeroRobotAiState extends HeroAiState` 且 `HeroAiState implements InBattlePojo`
- **THEN** 子类不显式声明契约，`everyTouchedClassDeclaresExactlyOneLayer` 计为恰好一个契约
- **AND THEN** `pojoClassesHoldNoHandwrittenMethods` 对子类同样要求零手写方法

### Requirement: 未实现 Serializable 的类 SHALL NOT 使用 transient 字段

CI 形态门禁 SHALL 检出未实现 `java.io.Serializable` / `Externalizable`（含继承链）的类上的任何 `transient` 字段（J4），报违规；无 Java 原生序列化路径时该修饰符无效果且误导读者。存量 transient 已全部删除，门禁对任何新出现的字段直接报违规。

#### Scenario: 无效 transient 被拦截

- **WHEN** `Hero` 继承链无任何类实现 Serializable，而 `private transient HeroAiState heroAi` 存在
- **THEN** 门禁报 J4 违规
- **AND THEN** 删除 `transient` 并订正字段注释后恢复绿灯

#### Scenario: 有序列化语义时放行

- **WHEN** 类实现 Serializable 且其字段标 transient
- **THEN** J4 不报该字段

### Requirement: 四项卫生判据 SHALL 由 CI 纯全量硬门禁强制执行，无基线豁免

`scripts/ci/check_layer_hygiene.py` SHALL 接入 `check_all.py` 作为全量步骤（新写代码即合规），SHALL 提供 `--self-test` 七组十二断言真红锁定判据不被改空；存量违规清零后 SHALL 为纯全量硬门禁：无基线文件、无登记豁免、无销项分支，任何 J1~J4 违规 SHALL 直接报 VIOLATION 并以非零码阻断。规范条款 SHALL 同步落到规则文档、openspec config、change-review 工作流、实施 / 评审 agent 与架构原则五处执行点。

#### Scenario: 真红锁定判据

- **WHEN** 把 J1 的 `static final` 匹配从脚本中删掉
- **THEN** `--self-test` 的 J1 用例 FAIL，六点真红中的对应点 FAIL
- **AND THEN** 逐字恢复后门禁与测试恢复 GREEN

#### Scenario: 纯全量硬门禁无豁免

- **WHEN** 在任一 `src/main/java` 文件注入一个 J1~J4 违规（无基线文件可登记）
- **THEN** 门禁直接报 VIOLATION 并以非零码失败
- **AND THEN** 删除违规后恢复绿灯；`--self-test` 与 `LayerHygieneContractTest` SHALL 锁定无基线读取、无销项分支

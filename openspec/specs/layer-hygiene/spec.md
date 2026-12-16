# layer-hygiene Specification

## Purpose

把四层架构（controller / service / dao / pojo）从「声明即纳入」的被动门禁，补成覆盖静态常量位置、契约声明覆盖、类名后缀一致性、transient 有效性、实体间引用、实体 setter 写入入口、`*Utils` 职责边界与战斗内子域对根对象反向依赖的可判定卫生规范，使 `Hero` 这类 POJO 不再混排静态常量与误导性修饰符，使 `HeroAiController` 这类游离业务类与 `BattleGoodsRuleUtils` 这类业务 Utils 不再绕过 POJO 贫血判据与四层契约，使声明 `InBattle*` 契约的类经编译期 DI 图注入实际依赖而非经根对象 accessor 转发。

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

CI 形态门禁 SHALL 检出类名带 Controller / Service / Dao / Pojo / Facade / Registry / Manager / Repository 后缀却未声明任何契约的类（J2），SHALL 检出后缀与所声明契约层次不一致的类（J3）；装配类、框架类、与游戏业务逻辑无关的通用 `*Utils` 与既有 `BattleSession` facade 按登记豁免。承载游戏业务逻辑的 `*Utils` SHALL NOT 因后缀获得 J2 豁免，SHALL 由 J8 检出。继承基类契约的子类 SHALL 视为已声明且 SHALL NOT 重复声明。新写代码即被拦，存量已于治理 change 逐批清零，现无任何登记豁免。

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

### Requirement: 实体类 SHALL NOT 以字段持有其它实体类型（J6）

卫生门禁 SHALL 扫描声明实体身份角色接口或战斗内 pojo / dao 契约的类，检出以其它实体类型为类型的字段并报 J6 违规；跨实体引用 SHALL 只以基本类型主键表达。该判据 SHALL 为纯全量硬门禁，无基线、无登记豁免。

#### Scenario: 实体对象引用字段被拦截

- **WHEN** 一个实体类存在以另一实体类为类型的字段
- **THEN** `check_layer_hygiene.py --all` SHALL 报 J6 违规、给出文件路径与字段名并以非零码失败

#### Scenario: 改为主键后恢复绿灯

- **WHEN** 该字段改为基本类型主键且调用点改经数据源按主键解析
- **THEN** J6 SHALL 不再报该项，`--self-test` 与 `LayerHygieneContractTest` SHALL 保持绿灯

### Requirement: 业务侧 SHALL NOT 直接调用实体的状态写入方法（J7）

卫生门禁 SHALL 检出 controller / service 层源码里对实体实例的状态写入方法调用并报 J7 违规；只有与游戏业务逻辑无关的通用 `*Utils` 静态工具调用不是实体实例写，SHALL NOT 计入 J7；承载游戏业务逻辑的 `*Utils` 内对实体实例的写入 SHALL 计入 J7。状态变更 SHALL 只经 dao 层以主键定位的具名更新入口。该判据 SHALL 为纯全量硬门禁，无基线、无登记豁免。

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

### Requirement: `*Utils` 类 SHALL 只承载与游戏业务逻辑无关的通用工具

`*Utils` 类 SHALL 只承载与游戏业务逻辑无关的通用工具（数学 / 网络 / 环境、纯值对象转换等）；源码 SHALL NOT 引用游戏领域类型、持有业务运行态字段或依赖战斗能力域窄接口。承载游戏业务逻辑的类 SHALL 归位 controller / service / dao / pojo 四层之一并声明恰好一个层次契约，由 J8 判据全量检出。44 条存量业务 Utils 已逐批归位四层并把状态写收口到 dao 具名更新入口；J8 现为纯全量硬门禁：无基线文件、无基线读取、无 STALE 销项分支，任何业务 `*Utils` SHALL 直接报 VIOLATION 并以非零码阻断。`--self-test` 的 J8 具名真红与 `LayerHygieneContractTest` 源码锁 SHALL 锁定无基线形态；规范条款 SHALL 同步落到规则文档、openspec config、change-review 工作流、实施 / 评审 agent 与架构原则检查项 19。

#### Scenario: 业务 Utils 被 J8 拦截

- **WHEN** 新增或修改一个 `*Utils` 类，其源码引用游戏领域类型或持有业务运行态字段
- **THEN** 卫生门禁 SHALL 报 J8 违规、给出文件路径并以非零码失败

#### Scenario: 通用工具类放行

- **WHEN** 一个 `*Utils` 类只做数学 / 网络 / 环境或纯值对象转换，不引用游戏领域类型
- **THEN** J8 SHALL NOT 报该项，且 J2 / J7 的通用工具豁免仍生效

#### Scenario: 纯全量硬门禁无豁免

- **WHEN** 在任一 `src/main/java` 文件注入一个业务 `*Utils`（无基线文件可登记）
- **THEN** 门禁 SHALL 直接报 VIOLATION 并以非零码失败
- **AND THEN** 删除违规后恢复绿灯；`--self-test` 与 `LayerHygieneContractTest` SHALL 锁定无基线读取、无销项分支

#### Scenario: 真红锁定判据与无基线形态

- **WHEN** 从脚本中删掉 J8 的匹配判据，或恢复基线读取 / 生成分支
- **THEN** `--self-test` 对应 J8 用例与 `LayerHygieneContractTest` SHALL FAIL，逐字恢复后 SHALL 恢复 GREEN

### Requirement: 声明 InBattle 四层契约的类 SHALL NOT 以字段持有 BattleSession 根对象，依赖 SHALL 经编译期 DI 图注入子域服务 / 只读窄接口

卫生门禁 SHALL 沿 `extends` 链判定直接声明的 `InBattleController` / `InBattleService` / `InBattleDao` / `InBattlePojo` 契约，检出以 `BattleSession` 为类型的类体字段并报 J9 违规，SHALL 给出文件路径与字段名；判据只按契约族判定，SHALL NOT 按包路径提供可扩充豁免清单，`Process*` / `TcpSession*` 作用域与方法参数 / 局部变量 SHALL NOT 被误判。战斗内 service / dao 之间 SHALL 经编译期 DI 图注入子域服务或只读窄接口，SHALL NOT 经根对象 accessor 取子服务。16 条存量已由 change `decouple-battle-services-from-root` 逐批销项至 0，`scripts/ci/layer_hygiene_j9_allowlist.txt` 已删除；J9 现为纯全量硬门禁：无基线文件、无基线读取、无 STALE 销项分支，任何违规 SHALL 直接报 VIOLATION 并以非零码阻断，与 J1~J4 / J6 / J7 / J8 同形态。

#### Scenario: S1 契约类持有根对象字段被拦截，作用域与局部变量放行

- **WHEN** 运行 `check_layer_hygiene.py --all` 扫描 8 个模块 `src/main/java`，一个 `InBattleService` 类存在 `private final BattleSession battleSession;` 字段；同时在 `ProcessService` 类、无契约类、只有 `BattleSession` 局部变量的方法里注入同类形态
- **THEN** 前者 SHALL 报 `VIOLATION J9` 并以非零码失败，后者 SHALL NOT 报 J9；继承基类契约的子类持有该字段 SHALL 同样报 J9
- **AND THEN** 删掉门禁里的 J9 判据 SHALL 令 `--self-test` 的 `J9_ROOT_FIELD_TRUE_RED` 与 `LayerHygieneContractTest` 的 S7 源码锁 FAIL，逐字恢复后 GREEN

#### Scenario: 纯全量硬门禁无豁免

- **WHEN** 在任一 `src/main/java` 文件注入一个 J9 违规（无基线文件可登记）、把该文件登记进 J5 基线、或让 J9 与 J1 同时命中同一文件
- **THEN** 门禁 SHALL 直接报 `VIOLATION` 并以非零码失败，SHALL NOT 存在可登记放行的基线文件
- **AND THEN** `--self-test` 的 `J9_PURE_GATE_TRUE_RED` / `J9_HARD_COMBO_TRUE_RED` / `J9_NO_BASELINE_GATE_GREEN` / `J9_EVALUATE_HAS_NO_J9_BASELINE_PARAM` / `J9_GATE_HAS_NO_BASELINE_LOAD` 与 `LayerHygieneContractTest` 源码锁 SHALL 锁定无基线形态

#### Scenario: 注入点缺失 SHALL 被检出

- **WHEN** 移除 `config.yaml` 的 J9 注入、删掉 `check_all.py` 第 11 步、删掉规则文档 4.1.2 的 J9 条款或删掉语义锁的 S7 断言
- **THEN** SHALL 分别报注入点缺失 / 步骤缺失 / 源码锁失败并 FAIL
- **AND THEN** `openspec validate --changes` 与 `openspec validate --specs` SHALL 通过，全套 `check_all.py` 13 步 SHALL ALL CHECKS PASSED

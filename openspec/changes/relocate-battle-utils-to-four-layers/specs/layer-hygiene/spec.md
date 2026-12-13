# Spec Delta

## ADDED Requirements

### Requirement: `*Utils` 类 SHALL 只承载与游戏业务逻辑无关的通用工具

`*Utils` 类 SHALL 只承载与游戏业务逻辑无关的通用工具（数学 / 网络 / 环境、纯值对象转换等）；源码 SHALL NOT 引用游戏领域类型、持有业务运行态字段或依赖战斗能力域窄接口。承载游戏业务逻辑的类 SHALL 归位 controller / service / dao / pojo 四层之一并声明恰好一个层次契约，由 J8 判据检出，存量登记只减不增的基线并逐批销项。

#### Scenario: 业务 Utils 被 J8 拦截

- **WHEN** 新增或修改一个 `*Utils` 类，其源码引用游戏领域类型或持有业务运行态字段
- **THEN** 卫生门禁 SHALL 报 J8 违规、给出文件路径并以非零码失败

#### Scenario: 通用工具类放行

- **WHEN** 一个 `*Utils` 类只做数学 / 网络 / 环境或纯值对象转换，不引用游戏领域类型
- **THEN** J8 SHALL NOT 报该项，且 J2 / J7 的通用工具豁免仍生效

#### Scenario: 归位后基线销项

- **WHEN** 某个基线内的业务 `*Utils` 改为对应四层类并声明恰好一个契约
- **THEN** J8 SHALL 不再报该项，基线条目 SHALL 由 STALE 强制销项

#### Scenario: 改动过的存量错位被阻断

- **WHEN** 相对 `origin/main` 有变更的文件仍登记在业务 Utils 存量基线内
- **THEN** 门禁 SHALL 报 CHANGED 并以非零码失败，SHALL NOT 靠基线放行

## MODIFIED Requirements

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

### Requirement: 业务侧 SHALL NOT 直接调用实体的状态写入方法（J7）

卫生门禁 SHALL 检出 controller / service 层源码里对实体实例的状态写入方法调用并报 J7 违规；只有与游戏业务逻辑无关的通用 `*Utils` 静态工具调用不是实体实例写，SHALL NOT 计入 J7；承载游戏业务逻辑的 `*Utils` 内对实体实例的写入 SHALL 计入 J7。状态变更 SHALL 只经 dao 层以主键定位的具名更新入口。该判据 SHALL 为纯全量硬门禁，无基线、无登记豁免。

#### Scenario: 业务侧直接写实体被拦截

- **WHEN** service 层源码新增一处实体状态写入方法调用
- **THEN** `check_layer_hygiene.py --all` SHALL 报 J7 违规并以非零码失败

#### Scenario: 改用具名更新入口后恢复绿灯

- **WHEN** 该调用改为以主键调用 dao 层具名更新函数
- **THEN** J7 SHALL 不再报该项，且运行期状态变更结果 SHALL 与改动前一致

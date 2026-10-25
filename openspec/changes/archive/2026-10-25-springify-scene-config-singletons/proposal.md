## Why

scene-server 里有一批"进程级配置 / 管理器"是**手写静态单例**：
`private static final X INSTANCE = new X();` + `public static X getInstance()`，
由**类初始化**而不是 Spring 容器来保证进程内只有一份。

全量盘点（scene-server，共 11 个）：

| 类 | 定义位置 | `getInstance()` 调用点 |
|---|---|---|
| `SkillConfigManager` | `config/SkillConfigManager.java:52` | 70 |
| `UnitConfigManager` | `config/UnitConfigManager.java:179-181` | 68 |
| `PassiveSkillConfigManager` | `passive/PassiveSkillConfigManager.java:26-28` | 34 |
| `RobotAiConfigManager` | `ai/robot/RobotAiConfigManager.java:40` | 19 |
| `MapObjConfigManager` | `config/MapObjConfigManager.java:41-43` | 14 |
| `CommonWildMonsterConfigManager` | `config/CommonWildMonsterConfigManager.java:30-32` | 5 |
| `AltarBornNpcConfigManager` | `config/AltarBornNpcConfigManager.java:30-32` | 5 |
| `HeroBirthConfigManager` | `config/HeroBirthConfigManager.java:28-40` | 4 |
| `GuideBornNpcConfigManager` | `config/GuideBornNpcConfigManager.java:27-29` | 2 |
| `GuideHurtBuildConfigManager` | `config/GuideHurtBuildConfigManager.java:25-27` | 1 |
| `DamageCalculator` | `damage/DamageCalculator.java:31-33` | 0（仅定义，无外部调用） |

合计约 **222 处调用点**。

与工程既有做法不一致：`SsLocalCfgManager`、`BattlePhaseDurationConfig` 都是 Spring `@Component`。
手写单例带来的具体问题：

- 生命周期不在容器里：无法用 `@PostConstruct` 顺序，也无法被容器感知
- 加载时机绑定到类初始化：第一次 `getInstance()` 发生在谁身上不确定，
  排查"配置缺失"时很难定位（上一轮 NavMap / HeroBirthCfg 的排查就吃过这个亏）
- 测试无法替换实现：只能依赖真实 classpath 资源
- `BattleService` 里甚至出现了"两套入口"——
  `@Autowired(required = false) ... = HeroBirthConfigManager.getInstance()`（`BattleService.java:48-49`），
  容器里那份 bean 实际是摆设

按 Spring 最佳编程实践：进程级单例就应该由容器管理，调用点一律注入。
**不留 `getInstance()` 过渡桥接**——桥接会让"两套入口"长期存在，等于没改。

## What Changes

- 11 个类：加 `@Component`；构造函数由 `private` 改 `public`（构造里完成加载，
  与 `SsLocalCfgManager` 同款）；删除 `private static final X INSTANCE` 字段；
  **删除 `getInstance()`**
- 约 222 处调用点：改为注入（`Xxx.getInstance()` → 注入字段）
  - 实例上下文：使用类加 `@Autowired(required = false)` 字段（缺省 `new Xxx()`，
    保证单测 `new` 被测类时不 NPE）
  - `static` 上下文里的调用：把该方法改成实例方法后注入，或由调用方传参；
    SHALL NOT 在 static 上下文里反向取容器 bean
- `BattleService.java:48-49`：字段缺省值改为 `new HeroBirthConfigManager()`
- 同步落地团队规则：新增 `.codebuddy/rules/禁止手写进程级单例.md`，
  明确"进程级单例一律用 Spring bean，禁止手写 INSTANCE/getInstance()，
  禁止用 getInstance() 做过渡桥接"

## Capabilities

### New Capabilities

- `scene-config-spring-beans`：scene-server 进程级配置 / 管理器的生命周期归属——
  由 Spring 容器管理进程内单例，调用点一律注入

### Modified Capabilities

（无。现有 spec 均不涉及这些配置类的生命周期。）

## Impact

- 改上表 11 个类 + 约 222 处调用点所在的文件 + `BattleService.java:48-49`
- 新增 `.codebuddy/rules/禁止手写进程级单例.md`
- 无 proto / 无客户端 / 无协议变更；配置解析行为完全不变
- 风险：
  - 调用点分散，改造量大；按调用点从少到多的顺序分批推进，每批跑一次
    `mvn -pl scene-server test`
  - 部分调用点在 `static` 上下文，需先把方法改成实例方法（会牵动调用链），
    这类改动单独登记
  - `DamageCalculator` 目前无外部调用点，改完后若将来被注入使用需确认它无状态
- 回归：每批 `mvn -pl scene-server test`；最后全量 `mvn test`、
  `mvn clean install -DskipTests`；再重启 all-in-one 用 Unity 客户端确认
  英雄仍出现在泉水起始点、野怪刷新与技能正常

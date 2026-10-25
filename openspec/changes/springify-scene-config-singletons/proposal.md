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

## What Changes

**一期（本 change 落地）**：11 个类全部改成 Spring 管理的进程单例

- 类上加 `@Component`；构造函数由 `private` 改 `public`（构造里完成加载，
  与 `SsLocalCfgManager` 同款）
- 删除 `private static final X INSTANCE` 字段
- `getInstance()` 保留为**过渡桥接**：优先从 Spring 容器取
  （`ApplicationContextProvider.getBean`），容器不可用时（单测等无上下文场景）回退 `new`，
  并标注 `TODO` 指向二期
- **调用点一个都不改**：222 处 `Xxx.getInstance()` 保持不变，行为等价
- `BattleService.java:48-49` 的缺省值从 `getInstance()` 改为 `new HeroBirthConfigManager()`

**二期（后续 change，本 change 只做计划与分批清单）**：按调用点分批改 `@Autowired` 注入，
分批跑回归，最后删除全部 `getInstance()` 桥接。

为什么要分期：222 处调用点里有一部分位于 `static` 上下文（工具类 / 静态方法），
无法直接注入，需要先改造调用链；一次性全改无法分批验证风险。

## Capabilities

### New Capabilities

- `scene-config-spring-beans`：scene-server 进程级配置 / 管理器的生命周期归属——
  由 Spring 容器管理进程内单例，`getInstance()` 只是过渡桥接

### Modified Capabilities

（无。现有 spec 均不涉及这些配置类的生命周期。）

## Impact

- 改上表 11 个类 + `BattleService.java:48-49`
- 一期**不改任何调用点**，无 proto / 无客户端 / 无协议变更；配置解析行为完全不变
- 依赖：`ApplicationContextProvider`（已存在，`config/ApplicationContextProvider.java`）
- 风险：
  - 这些类中有若干在构造里读 classpath 资源，改为 Spring bean 后加载发生在容器启动时，
    资源缺失会在启动日志里集中暴露（比类初始化时机更可观测，符合预期）
  - `DamageCalculator` 目前无外部调用点，改完后若将来被注入使用需确认它无状态
- 回归：`mvn -pl scene-server test`、全量 `mvn test`、`mvn clean install -DskipTests`，
  再重启 all-in-one 用 Unity 客户端确认英雄仍出现在泉水起始点、野怪与技能配置正常

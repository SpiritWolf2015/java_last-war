## Why

上一轮修复英雄出生点时新增的 `HeroBirthConfigManager` 沿用了 `CommonWildMonsterConfigManager` 那套
**手写静态单例**：`private` 构造 + `static final INSTANCE` + `getInstance()`（`HeroBirthConfigManager.java:27-41`）。
它与本工程其它"进程级配置"的既有做法不一致：

- `SsLocalCfgManager`、`BattlePhaseDurationConfig` 都是 Spring `@Component`，由容器保证进程内一份实例
- `BattleService` 为了兼容两种生命周期，写成了
  `@Autowired(required = false) private HeroBirthConfigManager heroBirthConfig = HeroBirthConfigManager.getInstance();`
  （`BattleService.java:48-49`）——等于同时存在"容器 bean"和"静态单例"两个实例，
  容器里的那份只是摆设，真正被用的是静态单例
- 静态单例的加载发生在类初始化时，不受 Spring 生命周期管理：无法用 `@PostConstruct` 顺序、
  无法在测试中替换为构造好的实例（测试只能依赖真实 classpath 资源）

本次把它改成 Spring 管理的进程单例 bean，与 `SsLocalCfgManager` 对齐。

（说明：工程里 `UnitConfigManager`、`CommonWildMonsterConfigManager` 仍是手写单例，
本次**不动**它们——按用户指定范围只改 `HeroBirthConfigManager`，其余留待后续单独 change，
避免一次改动波及机器人配置与野怪刷新。）

## What Changes

- `HeroBirthConfigManager`：`private` 构造改为 `public`；删除 `static INSTANCE` 与 `getInstance()`；
  类上加 `@Component`，构造里完成 XML 加载（与 `SsLocalCfgManager` 同款：容器保证进程内一份）
- `BattleService`：字段改为 `@Autowired(required = false)` 且缺省值 `new HeroBirthConfigManager()`
  （单测 `new BattleService()` 时仍可用），不再引用 `getInstance()`
- `HeroBirthConfigManagerTest`：`getInstance()` 改为 `new HeroBirthConfigManager()`
- 行为不变：解析字段、回退顺序、告警文案都保持原样

## Capabilities

### New Capabilities

- `hero-birth-config`：英雄出生点配置的加载方式与生命周期归属（Spring 进程单例 bean，
  对齐 `SsLocalCfgManager`）

### Modified Capabilities

（无。`game-object-appear` 只约束 GOAppear 字段取值，不关心配置类的生命周期。）

## Impact

- 改 `scene-server/.../config/HeroBirthConfigManager.java`、`.../battle/service/BattleService.java`、
  `scene-server/src/test/.../config/HeroBirthConfigManagerTest.java`
- 无 proto / 无客户端 / 无协议变更；出生点取值逻辑完全不变
- 风险：`all-in-one` 里 `HeroBirthConfigManager` 与 `BattleService` 的装配顺序由容器保证，
  不再依赖类初始化时机；需确认启动时 `[HeroBirthCfg] loaded mapCount=...` 仍在
- 回归：`mvn -pl scene-server test`、全量 `mvn test`、`mvn clean install -DskipTests`，
  再重启 all-in-one 用 Unity 客户端确认英雄仍出现在泉水起始点

## Why

`BattleService.java:49-50`：

```java
/**
 * 未装配时（单测直接 new 本类）使用静态单例，避免注入缺失导致 NPE。
 */
@Autowired(required = false)
private HeroBirthConfigManager heroBirthConfig = new HeroBirthConfigManager();
```

`HeroBirthConfigManager` **已经是 Spring `@Component`**（`HeroBirthConfigManager.java:26`，
且有 public 构造器 `:50`）。这里用字段初始化 `new` 出一个实例，意味着：
容器里那份 bean 形同摆设，真正生效的是这个手工 new 出来的对象。

这直接违反 `.codebuddy/rules/禁止手写进程级单例.md` 的规则 1 / 规则 3：
规则 §3 第 3 条**正是以 `BattleService` 的这行代码作为反面教训**（"两套入口会互相打架"）。
注释里"未装配时使用静态单例避免 NPE"属于规则明令禁止的过渡桥接。

（来源：WF-3 评审确认的 low 级 finding，已过对抗验证。）

## What Changes

- 去掉字段初始化 `new`，改为纯注入字段（去掉 `required = false`，装配失败快速失败）
- 解决“单测直接 new BattleService 时为 null”的问题：按规则 §5 二选一
  ——用例显式 `new` 一份真实配置后反射注入；**不留中间态**
- 同文件同形态的 `battlePhaseDurations`（`BattleService.java:41-42`）一并纳入本 change
- 两个字段在 `BattleService` 外无其它使用点（已检索确认），改动面可控

## Capabilities

### New Capabilities

（无。）

### Modified Capabilities

- `scene-config-spring-beans`：新增一条要求——进程级单例的注入字段 SHALL NOT 使用 `new` 兜底初始化，
  无容器场景 SHALL 显式构造后注入 / mock，bean 缺失 SHALL 快速失败

（不改变英雄出生点配置与阶段时长的取值逻辑，只改依赖获取方式。）

## Impact

- 改 `BattleService.java` 两处字段声明 + 3 个测试类（共 8 处 `new BattleService()` 中的 8 处装配点按需补齐）
- 风险：若有测试依赖“直接 new BattleService 也能拿到默认配置”，需同步改造（已定位 3 个）
- 收益：消除容器 bean 与手工实例并存的状态，配置加载时机回到容器启动阶段（可观测），
  启动阶段不再重复解析一遍出生点 XML

> **状态：已补齐 design / specs / tasks，进入实施。** 本 change 由 `change-review`（WF-3）评审发现。
> 不在范围内：`BattleSession.java:185-339` 的 8 个无 `@Autowired` 的 `new XxxConfigManager()`，单独登记。
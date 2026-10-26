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

- 去掉字段初始化 `new`，改为注入（与文件现有 `@Autowired` 风格一致，或改构造器注入）
- 解决"单测直接 new BattleService 时为 null"的问题：按规则要求二选一
  ——要么测试改走 Spring 上下文，要么把该依赖变成显式参数；**不留中间态**
- 该字段目前在 `BattleService` 外无其它使用点（已检索确认），改动面可控

## Capabilities

### New Capabilities

（无。）

### Modified Capabilities

（无 spec 语义变更：本 change 是纯依赖注入方式重构，不改变英雄出生点配置的取值逻辑。）

## Impact

- 只改 `BattleService.java` 一处字段声明与相关测试
- 风险：若有测试依赖"直接 new BattleService 也能拿到默认配置"，需同步改造
- 收益：消除容器 bean 与手工实例并存的状态，配置加载时机回到容器启动阶段（可观测）

> **状态：仅登记，未实施。** 本 change 由 `change-review`（WF-3）评审发现，
> 目前只写 proposal 记录问题与方向；实施前需补 `design.md` / `tasks.md` / `specs/`。
# Proposal

## Why

里程碑 S-3 第三批：继续按类分批消除四层类 static 方法，销 2 条基线
（75 → 73，761 → 711 方法）。同时对前两批遗留的测试夹具构造参数与
反射注入做集中收口。

## What Changes

- `ProcessBattleUserInfoQueryDao`（35 方法）与 `ProcessBattleInfoQueryDao`
  （15 方法）改实例方法 + `final` 类；调用方 `BattleService` /
  `BattleEntryAppService` / `BattleMessageService` 经 `@Inject` 构造注入，
  无参兼容构造显式置 null，测试夹具用 `setField` 注入新依赖。
- 尝试批量处理 `ProcessNpcQueryDao` / `BattlePojoQueryDao` /
  `ProcessGameObjectQueryDao` 时实证发现调用方 `NpcService` /
  `GameObjectService` 自身仍有 static 方法，注入字段会落入静态上下文，
  按「SHALL NOT 靠一次性全量改写」回退这 3 类并恢复基线条目。
- 夹具长尾：补 `new Xxx(...)` 创建处参数、import 位置、行宽折行、
  `BattleHeroTypeAssignerWiringTest` 构造签名断言、
  多个 `new BattleService()` 测试的反射注入。

## Impact

- 第 19 步 `files=73 methods=711 allowlist=73 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。

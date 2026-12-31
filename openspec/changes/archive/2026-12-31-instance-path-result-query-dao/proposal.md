# Proposal

## Why

里程碑 S-1 第一批：示范「static 方法 → 实例方法 + 编译期 DI 注入」的目标形态。
挑 `ProcessAStarPathResultQueryDao`（2 个 static 方法、3 个调用点、
调用方与 dao 的 scope 可由 `@BattleScope` 图解析），验证跨族只读豁免与
Dagger 构造参数注入不触发第 14 / 18 步门禁。

## What Changes

- `ProcessAStarPathResultQueryDao` 改 `final` 类（发布后只读豁免），
  `isSuccess` / `getPath` 由 static 改实例方法，`@Inject` 无参构造不变。
- `NavigationService`（`InBattleService`）与 `BattleUnitMovementService`
  （`ProcessService`）的 `@Inject` 构造加 `ProcessAStarPathResultQueryDao`
  参数、字段承接，3 处调用改实例形式。
- `static_layer_methods_allowlist.txt` 销 1 条（88 → 87，795 → 793 方法）。

## Capabilities

### Modified Capabilities

- `no-static-layer-methods`：新增实例注入形态 Requirement 与 S3 Scenario。

## Impact

- 第 19 步 `files=87 methods=793 allowlist=87 violations=0`；
  第 14 步 `refs=174 targets=59 allowlist=34 violations=0`（新增 3 条只读豁免引用）；
  编译期图由 `mvnw.cmd -pl scene-server -am test-compile` 校验。
- **BREAKING**：构造签名与字段形态变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。

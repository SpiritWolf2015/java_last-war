# Proposal

## Why

用户复核提交历史指出四层类里的 `static` 方法绕过编译期 DI。全库实测
88 个四层类 / 795 个 static 方法，SHALL 由门禁锁定后逐批改为实例方法 + DI 注入。

## What Changes

- 新增 `check_static_layer_methods.py` 与 `check_all.py` 第 19 步：
  九类契约判定面、`static` 方法检出、`static_layer_methods_allowlist.txt`
  只减不增基线（88 条 / 795 方法）、四类违规、`--self-test` 九组具名真红。
- 新增 `StaticLayerMethodContractTest`；18 处步骤标签与 11 个语义锁断言
  同步到 `[N/19]`。
- 六处执行点：`openspec/config.yaml`、`change-review.js` 的
  `no-static-layer-methods` 维度、四个 agent 检查表、
  `openspec/architecture-principles.md`、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 第 11 节。

## Capabilities

### Added Capabilities

- `no-static-layer-methods`：新增四层禁 static 方法 Requirement 与 S1 Scenario。

## Impact

- 第 19 步 `files=88 methods=795 allowlist=88 violations=0`；
  全 19 步 exit=0，不改生产 Java 代码。

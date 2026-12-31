# Proposal

## Why

里程碑 S-5 第五批：把 `ProcessDamageResultQueryDao`（3 方法）的静态具名
入口改为 DI 实例方法，销 1 条基线（68 → 67，705 → 702 方法），
验证第 19 步门禁与其余 18 步计数保持绿。

## What Changes

- `ProcessDamageResultQueryDao` 改 `final` 类 + 实例方法
  （`getDamageType` / `getFinalDamage` / `isDodged`）。
- 唯一调用方 `DamageService`（`ProcessService`）的 `@Inject` 无参构造
  改为带参构造并持有 dao 字段，6 处调用改实例形式。
- 9 个测试文件的 31 处 `new DamageService()` 创建点补
  `new ProcessDamageResultQueryDao()` 参数与 import；
  6 个文件的 21 条超宽行按 120 行宽折行。
- 同族注入（ProcessService ← ProcessDao）不新增第 14 步跨族引用，
  `cross_scope_dependency_allowlist.txt` 计数零变化。

## Impact

- 第 19 步 `files=67 methods=702 allowlist=67 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。

## 归档说明（2026-12-31）

- S-5：查询 dao 实例入口覆盖到伤害结果域；本批再次验证
  「调用方有 `@Inject` 构造 + 创建点可全量替换」是可靠收口形态。

# Tasks

## 1. 批量试点实证

- [x] 1.1 盘点 19 个 dao 的目标类名、引用面与 3 处命名冲突；
  验证：与 `design.md` Context 表一致。
- [x] 1.2 临时迁移 17 个无冲突 dao（契约 `InBattleDao`、移包 `battle/world/`、
  去 `Process` 前缀、全局替换引用），首轮编译暴露 5 个 `@Singleton` 组件的
  `IncompatiblyScopedBindings` 与 1 处接口 import 缺失；
  去掉 `@BattleScope` 后 `test-compile` exit=0。
  验证：临时改动逐字回退后 `git status` 仅规划产物。
- [x] 1.3 记录两道门禁连锁：第 14 步 7 个 `UNDECLARED_CROSS_SCOPE_TARGET`、
  第 17 步 2 处 X1；其余 6 道门禁全绿。
  验证：违规明细与 `design.md` D1 一致。

## 2. 论证产物

- [x] 2.1 写 `proposal.md` / `design.md`：三条根因、D2 真实前置条件顺序、
  D3 样板适用范围修订；验证：`openspec validate audit-bulk-dao-scope-migration --strict` exit=0。
- [x] 2.2 确认归档文字冻结：`migrate-position-query-dao-scope/design.md` D4 零改动，
  本 change 显式互相指向；验证：`git diff` 不含该归档目录。

## 3. 验收

- [x] 3.1 全 20 步 `python scripts/ci/check_all.py` exit=0、全库 `mvnw.cmd -q test` exit=0、
  `openspec validate --changes --strict` 与 `--specs` 通过；
  验证：`ALL CHECKS PASSED`，第 3 步 16 条 / 第 13 步 8 条 calls=10 /
  第 14 步 1 条 / 第 15-20 步计数零变化。
- [x] 3.2 生产代码、门禁脚本、基线、主 spec、5 个 `.proto` 与只读外部源码零改动；
  验证：回退后 `git status --short` 仅 `.tmp_*` 诊断脚本与本 change 目录，`.tmp_*` 已清理。
- [x] 3.3 change 归档并本地提交（未 push），归档说明登记 D2 的前置条件顺序。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出 commit hash。

## 4. 归档说明（2027-01-02）

- 本 change 订正 `openspec/changes/archive/2027-01-02-migrate-position-query-dao-scope/design.md`
  D4 的「其余 19 个 dao 可按同一模式批量推广」结论；归档原文按「只增不改留档」冻结，
  两处互相指向。
- 订正结论：批量迁移在当前基线下不可行，三条根因为 DI 作用域非单一、J10 跨族字段
  无法靠只读化收口、X1 异族返回；样板结论只适用于单一 `BattleComponent` 引用的 dao。
- 真实前置条件顺序（design.md D2）：process/ 承载类契约作用域对齐 → J10 跨族字段收口 →
  批量 dao 同族化 + 移包 → 首参按主键化。
- 验收证据：`check_all.py` 全 20 步 exit=0、全库 `mvnw.cmd -q test` exit=0、
  `openspec validate --changes --strict` 与 `--specs` 通过；生产代码零改动，
  批量试点改动已逐字回退。

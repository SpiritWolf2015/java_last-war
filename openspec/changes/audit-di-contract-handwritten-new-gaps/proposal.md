# Proposal：评估 DI 契约覆盖率门禁对手写 `new` 构造点的盲区

## Why

`align-battle-id-generator-single-owner` 实施时发现：进程级单例
`BattleIdGenerator` 长期未声明 `Process*` 契约却未被门禁拦住，原因是
`scripts/ci/check_di_contract_coverage.py:96-137` 的 `collect_points` 只识别
4 类 Dagger 锚点（`@Provides` 返回类型 / `@BindsInstance` / `*Seed` 的
`private final` 字段 / `@Inject` 构造器），**手写 `new Xxx()` 的显式装配对象
不进入构造点集合**。该 change 用 `@Provides` 转发让发号器单独合规，但只是
收敛了一个类；同类盲区还有多少、修脚本会牵连多大范围，尚未评估。

按「不静默扩范围 / 越界发现另开 change 登记」，本 change 单独评估盲区范围、
门禁口径缺陷与分批治理路径。

## What Changes

本 change 是**只读评估与结论登记**，SHALL NOT 修改
`check_di_contract_coverage.py` 判据、SHALL NOT 批量补契约、SHALL NOT 向
`di_contract_allowlist.txt` 新增条目、SHALL NOT 改任何 Java 生产代码。产出：

1. 全库实测：装配类文件、`new Xxx(` 类型、当前构造点集合的四象限分类与模块分布。
2. 门禁口径缺陷：`scope` 用 `"/battle/"` 子串判定会把 `central-server` 的
   `battle/` 业务包误判为战斗级。
3. 影响面与分批建议：判据先行、按模块分批、增量 ratchet + allowlist STALE 销项。

## Capabilities

评估阶段无 spec 级行为变更；2026-11-28 用户裁定实施后，新增 capability
`di-contract-coverage` 的 ADDED Requirement（手写 new 判据与 scope 口径），
`.openspec.yaml` 的 `skip_specs` 已移除。

## Impact

- 代码：无。仅新增本 change 的 `proposal.md` / `design.md` / `tasks.md`。
- 后续实施（待用户裁定）：预计触及 8 个模块的进程级/会话级/战斗内类，
  以及门禁脚本与 allowlist；属跨模块治理，SHALL 分多个子批、每批独立验证与
  独立本地 commit，不在本 change 内一次性完成。
- 无 C++ / Unity 源码改动；本 change 不产生 C++ 语义结论，按
  `移植文档沉淀规则.md` 第 4 节不适用按 server token 回写知识库。

# Tasks

## 1. 实证复核

- [x] 1.1 复核 `DaggerBattleRootComponent` 与 `BattleCapabilityModule:173` 的
  `@BattleScope` 构造点，确认 `Process*Dao` 与调用方同处战斗图；
  验证：生成源码行号与 `design.md` Context 表一致。
- [x] 1.2 试点 A（保持 `ProcessDao` + 注入 `UnitTable`）：编译 exit=0，
  第 14 步 `UNDECLARED_CROSS_SCOPE_TARGET UnitTable refs=2`，其余 5 道门禁全绿；
  验证：临时改动逐字恢复后 `git status` 零残留。
- [x] 1.3 试点 B（契约改 `InBattleDao` + 注入 `UnitTable`）：编译 exit=0，
  第 14 步 `refs=135 targets=39 allowlist=1 violations=0`，
  第 3 步 `CONTRACT_SCOPE_MISMATCH declared=battle measured=process`，其余门禁全绿；
  验证：临时改动逐字恢复后 `git status` 零残留。
- [x] 1.4 预检（单把 `Position` 改 `ProcessPojo`）：第 3/14/17 步共 15 处违规，
  写入 `design.md` D2 的 P2 连锁成本；验证：临时改动逐字恢复。

## 2. 论证产物

- [x] 2.1 写 `proposal.md` / `design.md`：订正 D4、量化三条路径、给出 D3 推荐顺序；
  验证：`openspec validate correct-process-dao-scope-argument --strict` exit=0。
- [x] 2.2 确认归档文字冻结：已归档 `semanticize-process-query-daos/design.md` 的
  D4 原文零改动，本 change 显式互相指向；
  验证：`git diff` 不含 `openspec/changes/archive/2027-01-02-semanticize-process-query-daos/`。

## 3. 验收

- [x] 3.1 全 20 步 `python scripts/ci/check_all.py` exit=0、全库 `mvnw.cmd -q test` exit=0、
  `openspec validate --changes --strict` 与 `--specs` 通过；
  验证：`ALL CHECKS PASSED`，第 3 步 16 条 / 第 13 步 8 条 calls=10 /
  第 14 步 1 条 / 第 15-20 步计数零变化。
- [x] 3.2 生产代码、门禁脚本、基线、主 spec、5 个 `.proto` 与只读外部源码零改动；
  验证：`git status --short` 仅本 change 目录，归档后为空。
- [x] 3.3 change 归档并本地提交（未 push），归档说明登记 D3 的后续里程碑顺序。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出本地 commit hash。

## 4. 归档说明（2027-01-02）

- 本 change 订正 `openspec/changes/archive/2027-01-02-semanticize-process-query-daos/design.md`
  D4 的「按主键化架构不可达」结论；归档原文按「只增不改留档」冻结，两处互相指向。
- 订正结论：`Process*Dao` 由 `@BattleScope` 的 `BattleComponent` 构造，注入战斗级数据源
  在 Dagger 层面可达；硬阻塞是第 14 步 J10 与第 3 步规则 7 两条只减不增基线。
- 后续里程碑顺序（design.md D3）：P3 单 dao 完整样板 → 批量契约同族化 + 移包 →
  基线销项与执行点同步 → 最后才把 dao 首参改为主键 / 不可变快照。
- 验收证据：`check_all.py` 全 20 步 ALL CHECKS PASSED、全库 `mvnw.cmd -q test` exit=0、
  `openspec validate --changes --strict` 与 `--specs` 通过；生产代码零改动，
  `git status` 仅本归档目录；全库测试与全 20 步基于同一代码状态。

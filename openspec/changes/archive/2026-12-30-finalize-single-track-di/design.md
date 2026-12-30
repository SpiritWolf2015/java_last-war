# Design（单轨门禁由只减不增基线转纯全量硬门禁）

## Context（实证）

第二十四批后第 18 步 `scanned=1500 hits=0 allowlist=0 violations=0`，
`di_single_track_allowlist.txt` 只剩 3 行头注释。脚本形态仍为 M2-1 建立时的
「基线比对」：`load_allowlist()` 读文件、`evaluate(hits, entries)` 同时判
`UNDECLARED_DI_NEW` 与 `STALE`、`run()` 打印 `allowlist=N`。
`DiSingleTrackContractTest.s12AllowlistShallStayShrinkOnly` 仍读取该文件并断言
4 字段条目格式；`--self-test` 仍保留 `ALLOWLIST_GREEN` / `STALE_TRUE_RED` 两个
基线用例。九处执行点（config / workflow / 4 agent / 规则文档 / check_all.py）
与主 spec S12 Requirement 均写「存量基线只减不增」。

判据复核：
1. `measure()` 的命中集合已按 `(源文件, 被构造类型)` 去重，并扣除
   `NAMED_ASSEMBLY_FACTORIES`（4 条）与 `RUNTIME_OWNER_CREATIONS`（22 条）
   两个有限具名例外；空基线下 `evaluate` 的 `hits - set(entries)` 已等价于
   「任何命中即违规」，删除基线读取不改变判定结果，只改变形态。
2. `DiSingleTrackContractTest` 的 S13 / S19 计数锁、`--self-test` 的
   `RUNTIME_OWNER_LIMITED_GREEN` / `NAMED_ASSEMBLY_FACTORY_GREEN`
   与本批无关，SHALL 一字不改。
3. 里程碑 delta `specs/single-track-di-closure/spec.md` 尚无对应主 spec
   （`openspec/specs/` 只有 `single-track-di-gate` 与 `battle-single-track-di`），
   归档前 SHALL 按 delta 内容创建主 spec。
4. 归档 change 目录里的历史文字按「只增不改留档」SHALL NOT 改写；
   本批只订正现行执行点与主 spec。

## Decisions

### D1 脚本转无基线纯全量硬门禁

删除 `ALLOWLIST_NAME` / `ALLOWLIST_HEADER` / `load_allowlist()`，
`evaluate(hits)` 只遍历 `hits` 产出 `VIOLATION UNDECLARED_DI_NEW`；
`run()` 直接对 `measure(root)` 求值并打印 `hits / violations`。
脚本不再出现 `STALE` / `allowlist` 读取分支，`self_test()` 中
`ALLOWLIST_GREEN` / `STALE_TRUE_RED` 换为
`NO_ALLOWLIST_HARD_GATE_TRUE_RED`（未登记构造边必红）与
`NO_BASELINE_READ_GREEN`（脚本源码无基线读取），具名真红总数守恒。
`RUNTIME_OWNER_CREATIONS` 与 `NAMED_ASSEMBLY_FACTORIES` 保持有限集合不变。

### D2 语义锁锁定形态而非条目

删除基线文件与 `DiSingleTrackContractTest` 的 `ALLOWLIST` 常量；
`s12AllowlistShallStayShrinkOnly` 改为 `s12PureHardGateHasNoAllowlist`：
断言脚本不含 `load_allowlist` / `ALLOWLIST_NAME` / `STALE` / 基线文件名、
断言 `def evaluate(hits` 与 `UNDECLARED_DI_NEW` 存在、
断言基线文件在仓库中不存在（形态锁），与 J8 / J9 清零后的形态锁同构。
`s12NamedTrueRedCasesShallBeDeclared` 的用例清单同步为 D1 的新用例名。

### D3 执行点与主 spec 同步

九处执行点把「存量基线 `di_single_track_allowlist.txt` 只减不增」订正为
「第 18 步为无基线、无销项分支的纯全量硬门禁」；`openspec/config.yaml`
三处 rules、`change-review.js` 的 `di-single-track` 维度、四个 agent 检查表、
`禁止手写进程级单例.md` 6.1 与 `check_all.py` 注释同步。
主 spec `single-track-di-gate` 的开头约定、S12 Requirement 与 S12 Scenario
去掉 `STALE` / 基线措辞，新增 S40 Requirement 与 Scenario 锁定形态；
`openspec/specs/single-track-di-closure/spec.md` 按里程碑 delta 创建。

### D4 里程碑归档

里程碑 tasks 1.5 / 1.6 与验收判据 2.1~2.4 全部勾选，
`openspec/changes/milestone-process-tcpsession-single-track-di/` 移至
`openspec/changes/archive/2026-12-30-milestone-process-tcpsession-single-track-di/`，
本子 change 同期归档，全部门禁与测试通过后本地 commit（未 push）。

### D5 实施结论（实测）

- 第 18 步 `scanned=1500 hits=0 violations=0`，输出不再含 `allowlist=N`；
  `--self-test` 11 个用例全绿（新增 `NO_ALLOWLIST_HARD_GATE_TRUE_RED` /
  `EMPTY_HITS_GREEN` / `NO_BASELINE_READ_GREEN`，替换原
  `ALLOWLIST_GREEN` / `UNDECLARED_TRUE_RED` / `STALE_TRUE_RED`），
  `RUNTIME_OWNER_LIMITED_GREEN`（22 条）与 `NAMED_ASSEMBLY_FACTORY_GREEN`（4 条）零变化。
- 形态锁自指问题：源码锁断言自身包含被查字符串，改用字符串拼接
  （`"load_" + "allowlist"` / `"STA" + "LE "` / `"di_single_track_" + "allowlist.txt"`）
  规避，判据强度不变。
- 第 14 步 `refs=159 targets=55 allowlist=45`、第 4 步 `points=356 compliant=294`、
  第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步计数零变化，全 18 步 exit=0。
- `DiSingleTrackContractTest` 定向测试通过；`openspec validate --changes --strict`
  与 `--specs` 通过（210 个 spec），全库 `mvnw.cmd -q test` exit=0，
  5 个 `.proto` 与只读外部源码零改动。
- 一次全库测试偶发 `AchievementManagerTest.testConcurrentProgressUpdate`
  并发期望值失败（既有 flaky 用例，与本批改动无关），定向重跑与独占全库重跑均绿，
  SHALL NOT 借机改动无关生产代码。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：判据单点收口、语义锁与执行点同步、无生产代码结构变更。
不新增 Spring 注解、不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

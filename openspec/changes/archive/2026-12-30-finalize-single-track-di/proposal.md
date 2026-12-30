# Proposal

## Why

里程碑 B / M2-6 `finalize-single-track-di`。第二十四批把
`di_single_track_allowlist.txt` 销至零条，第 18 步实测
`hits=0 / allowlist=0 / violations=0`；里程碑 design D2 要求此时
「基线清零、纯全量硬门禁、同步主 spec、归档本里程碑」。
当前脚本仍保留 `load_allowlist()` / `STALE` 销项分支与基线文件读取，
`DiSingleTrackContractTest` 与九处执行点文字也仍写「只减不增基线」，
与生效形态不一致。本批把判据形态收敛为无基线、无销项分支的纯全量硬门禁，
同步语义锁与执行点，创建 `single-track-di-closure` 主 spec，并归档里程碑。

## What Changes

- `check_di_single_track.py` 删除基线读取与 `STALE` 销项分支，
  `evaluate(hits)` 对任何未被有限具名例外放行的构造边直接报
  `VIOLATION UNDECLARED_DI_NEW`；`--self-test` 具名真红同步。
- 删除 `scripts/ci/di_single_track_allowlist.txt`。
- `DiSingleTrackContractTest` 的 S12 基线断言改为锁定
  「无基线读取 / 无销项分支 / 基线文件已删除」的源码形态锁。
- 九处执行点文字（config / workflow / 4 个 agent / 规则文档 /
  check_all.py）由「存量基线只减不增」订正为「纯全量硬门禁」。
- 主 spec `single-track-di-gate` 订正 S12 与约定口径并新增 S40 Scenario；
  按里程碑 delta 创建 `openspec/specs/single-track-di-closure/spec.md`。
- 里程碑 tasks 1.5 / 1.6 与验收判据全部勾选，里程碑 change 归档。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：订正基线口径，新增纯全量硬门禁形态 Requirement 与 S40 Scenario。

### Added Capabilities

- `single-track-di-closure`：里程碑 delta 主 spec 落地。

## Impact

- 门禁：第 18 步 `hits=0 violations=0` 且无基线读取；其余 17 步计数零变化。
- 代码：仅脚本、语义锁测试、配置 / 文档文字；Java 生产代码零改动。
- **BREAKING**：无（本批不含生产代码结构变更）。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-6 收尾：第 18 步由「只减不增基线比对」转为无基线读取、无销项分支的
  纯全量硬门禁，`di_single_track_allowlist.txt` 已删除；`DiSingleTrackContractTest`
  改用源码形态锁，九处执行点与主 spec 口径同步，
  `single-track-di-closure` 主 spec 落地。
- 全 18 步 exit=0（第 18 步 `hits=0 violations=0`）、全库测试 exit=0、
  `openspec validate --changes --strict` / `--specs` 通过（210 个 spec），
  5 个 `.proto` 与只读外部源码零改动。
- 里程碑 tasks 1.5 / 1.6 与验收判据 2.1~2.4 同期勾选并归档里程碑 change；
  一次偶发 flaky 用例见 design D5，未改动无关生产代码。

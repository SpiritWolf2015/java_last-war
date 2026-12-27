# Proposal

## Why

里程碑 `milestone-process-tcpsession-single-track-di` 实证：159 个 `Process*`/`TcpSession*`
实现类中仅 18 个带 `@Inject`；`check_di_contract_coverage.py` 的
`NO_NEW_LAYER_CONTRACTS` 只含 InBattle 三层，283 个构造点还把装配类文件里的手写 `new`
算作合法构造点。全库实测 **201 条**三族上层实现类手写 `new` 构造边（69 文件 / 130 类型）。

本 change 是 M2-1，负责把缺口变成**可判定的 CI 硬门禁**，为后续 M2-2~M2-6 逐批收敛到
编译期 Dagger 图或具名 owner 承载者提供只减不增基线与真红回归能力；不动业务代码。

## What Changes

- 新增 `scripts/ci/check_di_single_track.py`：按 `implements` 识别
  `ProcessController/Service/Dao` 与 `TcpSessionController/Service/Dao` 六类契约，
  全库检出 `new <Type>(` 构造边（按「源文件, 被构造类型」去重）。
- 新增 `scripts/ci/di_single_track_allowlist.txt` 只减不增基线，
  登记 201 条实测存量并标注 `assembly` / `runtime-owner` 分类；
  未登记构造边 / STALE 均阻断，SHALL NOT 追加新违规放行。
- 接入 `check_all.py` 第 18 步（17 步扩为 18 步），同步 9 处语义锁 `/17`→`/18` 断言。
- 新增 `DiSingleTrackContractTest` 源码语义锁与 `--self-test` 具名真红。
- 执行点注入：`openspec/config.yaml`、`change-review.js` 维度、四个 agent、
  `.codebuddy/rules/禁止手写进程级单例.md`、`openspec/architecture-principles.md` 检查项 25。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「三族手写 new 构造边 SHALL 可判定并逐批销项」Requirement
  与 Scenario。

## Impact

- 代码：仅新增脚本、基线、语义锁与执行点文档；`src/main` 业务代码零改动，
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：`check_all.py` 18 步；第 4 步 `--enforce-no-new`（InBattle 纯全量硬门禁）不变；
  第 3 步 16 条 / 第 13 步 8 条 / 第 14 步 refs=155 / 第 15、16 步 mode=full /
  第 17 步 140 条基线不变。
- 文档：纯 Java 架构门禁，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 `milestone-process-tcpsession-single-track-di` 的 M2-1，纯 Java 架构门禁与执行点，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- 最终回归：`check_all.py` 全 18 步 exit=0（第 18 步 hits=201 allowlist=201 violations=0）、`./mvnw -q -pl common -Dtest=DiSingleTrackContractTest test` 通过、`./mvnw -q test` 全库通过、`openspec validate --strict` 通过、5 个 `.proto` 与只读外部源码零改动。
- delta 同步主 spec：新增 `single-track-di-gate` capability（六类契约构造边判据与 S12 Scenario），`openspec validate --specs` 209 项通过。
- 存量 201 条基线（69 文件 / 130 类型）由 M2-2~M2-6 逐批销项；本 change 未动任何 `src/main` 业务代码，第 4 步 `--enforce-no-new` 一字未改。

# Proposal

## Why

M1-6 后全库 X1 / X2 / X3 违规数均为 0，`cross_family_pojo_access_allowlist.txt` 已无条目。
按里程碑 A D3 的 M1-7，把第 17 步从「只减不增基线」切换为「纯全量硬门禁」，
与 `check_process_layer_access.py` / `check_tcpsession_layer_access.py` 的目标态同构。

## What Changes

- 删除 `scripts/ci/cross_family_pojo_access_allowlist.txt`。
- `check_cross_family_pojo_access.py`：`evaluate(measured)` 直接报 `VIOLATION`，
  无基线读取 / 无 `STALE` / 无销项分支，输出 `mode=full`；`--self-test` 的基线一致性用例
  改为「纯全量硬门禁」形态并保留真红。
- `CrossFamilyPojoAccessContractTest`：断言基线文件已删除、`mode=full`、
  无 `def load_allowlist(` / `STALE ` / `ALLOWLIST_NAME`。
- `check_all.py` 第 17 步注释与输出同步；主 spec 追加「纯全量硬门禁」Requirement。
- 里程碑 A tasks 全部勾选，验收判据勾选，归档里程碑 change。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「第 17 步 SHALL 为纯全量硬门禁」Requirement。

## Impact

- 代码：判据脚本、语义锁、check_all 注释；删除基线文件。
- 门禁：第 17 步转 mode=full；其余 17 步不变。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 A / M1-7 与里程碑 `milestone-cross-family-pojo-ownership` 一并归档，纯 Java 架构收口，
  无 C++ 语义变更，不适用知识库回写。
- 删除 `cross_family_pojo_access_allowlist.txt`；第 17 步切换为纯全量硬门禁（`mode=full`、
  无基线读取 / 无销项分支），`CrossFamilyPojoAccessContractTest` 与 self-test 用例同步。
- 全库 X1 / X2 / X3 违规数为 0；里程碑 7 个子 change（M1-1~M1-7、含追加的 M1-3b / M1-3c）
  全部勾选，验收判据 2.1~2.4 全部勾选。
- 验证：全 18 步 exit=0、全库测试通过、`openspec validate --changes --strict` / `--specs` 通过；
  第 18 步 201 条 DI 基线、第 14 步 refs=155、5 个 `.proto` 零改动。

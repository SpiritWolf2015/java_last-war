# Proposal

## Why

里程碑 `milestone-cross-family-pojo-ownership` 实证：三族交叉 pojo 访问
（ProcessService 直接查/写 InBattlePojo、dao 把 pojo 返回给上层）落在现有 6 道判据之外。
本 change 是 M1-1，负责把缺口变成**可判定的 CI 硬门禁**，为后续 M1-2~M1-7 的逐批销项提供
只减不增基线与真红回归能力；不动任何业务代码。

## What Changes

- 新增 `scripts/ci/check_cross_family_pojo_access.py`：按 `implements` 识别三族 12 个契约，
  词法扫描 X1（dao 方法返回 pojo）/ X2（上层同族写或构造 pojo）/ X3（上层跨族碰 pojo）。
- 新增 `scripts/ci/cross_family_pojo_access_allowlist.txt` 只减不增基线，
  登记实测存量（未登记违规 / 调用数增加 / STALE 均阻断）。
- 接入 `check_all.py` 第 17 步（16 步扩为 17 步），同步 8 处语义锁 `/16`→`/17` 断言。
- 新增 `CrossFamilyPojoAccessContractTest` 源码语义锁与 `--self-test` 具名真红。
- 执行点注入：`openspec/config.yaml`、`change-review.js` 维度、四个 agent、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.3、
  `openspec/architecture-principles.md` 检查项 24。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「跨族 pojo 所有权门禁 SHALL 可判定并逐批销项」Requirement
  与 Scenario。

## Impact

- 代码：仅新增脚本、基线、语义锁与执行点文档；`src/main` 业务代码零改动，
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：`check_all.py` 17 步；第 3 步 16 条 / 第 4 步 283 点 / 第 13 步 8 条 / 第 14 步 refs=155 /
  第 15、16 步 mode=full 不变。
- 文档：纯 Java 架构门禁，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 `milestone-cross-family-pojo-ownership` 的 M1-1，纯 Java 架构门禁与执行点，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- 最终回归：`check_all.py` 全 17 步 exit=0（第 17 步 allowlist=140 violations=0）、`./mvnw -q -pl common -Dtest=CrossFamilyPojoAccessContractTest test` 通过、`./mvnw -q test` 全库通过、`openspec validate --strict` 通过、5 个 `.proto` 与只读外部源码零改动。
- delta 同步主 spec：新增 `cross-family-pojo-access-gate` capability（X1~X3 判据与 S11 Scenario），`openspec validate --specs` 208 项通过。
- 存量 140 条基线（123 文件）由 M1-2~M1-7 逐批销项；本 change 未动任何 `src/main` 业务代码。

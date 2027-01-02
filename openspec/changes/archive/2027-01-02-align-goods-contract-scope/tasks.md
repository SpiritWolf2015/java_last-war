# Tasks

## 1. 量化与选型

- [x] 1.1 逐条临时改契约并跑第 17/14 步，得到 11 条错位连锁成本表；
  验证：临时改动逐字回退，`git status` 零残留。
- [x] 1.2 预检 `GoodsConfig` + `GoodsManager` 成对改契约，连锁为 0；
  验证：与 `proposal.md` 表一致。

## 2. 落地销项

- [x] 2.1 两类 `implements` 改为 `ProcessPojo` / `ProcessDao`，import 同步；
  验证：`mvnw.cmd -pl scene-server -am test-compile -DskipTests` exit=0。
- [x] 2.2 `thread_ownership_contract_scope_allowlist.txt` 销掉两条；
  验证：第 3 步 `allowlist=9 violations=0 stale=0`，第 14 步 `refs=133 allowlist=1`。
- [x] 2.3 同步两处源码语义锁：`MessageHandlerManagerScopeContractTest` 基线计数锁
  11 → 9；`BattleLayerContractTest` 的 `GoodsConfig` 判定从 `InBattlePojo` 改为
  `ProcessPojo`；规则 7 / J10 判据与六处执行点文字未变。
  验证：`mvnw.cmd -q -Dsurefire.failIfNoSpecifiedTests=false -Dtest=*ContractTest test` 通过。

## 3. 验收

- [x] 3.1 `python scripts/ci/check_all.py` 全 20 步 `ALL CHECKS PASSED`；
  `mvnw.cmd -q test` 全库 exit=0；`openspec validate --changes --strict` 与 `--specs` 通过。
- [x] 3.2 第 3 步 16 条 / 第 13 步 8 条 calls=10 / 第 14 步 1 条 /
  第 15-20 步计数零变化或只减不增；5 个 `.proto` 与只读外部源码零改动，
  不适用知识库回写。
- [x] 3.3 change 归档并本地提交（未 push），归档说明登记 D2 剩余 9 条成本排序。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出 commit hash。

## 4. 验收证据（2027-01-02）

- `python scripts/ci/check_all.py`：exit=0，全 20 步 ALL CHECKS PASSED。
  第 3 步 `contract-scope: declared=407 allowlist=9 violations=0 stale=0`、
  第 14 步 `refs=133 targets=38 allowlist=1 violations=0`、
  第 4 步 `changed=2 violations=0`、第 17 步 `violations=0 mode=full`、
  第 18 步 `hits=0`、第 20 步 `violations=0 mode=full`。
- `mvnw.cmd -q test`（全库）：exit=0；`openspec validate --changes --strict` 与
  `--specs` 通过。
- 11 条错位逐条量化与「成对一起改」预检均为临时改动并逐字回退，零残留。
- 剩余 9 条成本排序见 design.md D2；5 个 `.proto` 与只读外部源码零改动，
  本轮无 C++ 语义变更，不适用知识库回写。

## 5. 归档说明（2027-01-02）

- 本 change 是 `audit-bulk-dao-scope-migration/design.md` D2 序 1 的第一批：
  `GoodsConfig` / `GoodsManager` 成对契约对齐并销项 2 条错位，规则 7 基线 11 → 9。
- 零连锁的关键是「dao 返回 pojo」的配对条目一起改；后续批次 SHALL 先量化再选型，
  成本排序见 design.md D2（`GameUnit` 第 17 步 39 处、`Position` 11 处需先收口跨族调用）。
- 语义锁同步：`MessageHandlerManagerScopeContractTest` 计数锁 11 → 9，
  `BattleLayerContractTest` 的 `GoodsConfig` 判定改为 `ProcessPojo`。

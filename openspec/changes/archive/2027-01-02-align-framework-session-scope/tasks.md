# Tasks

## 1. 实证与选型

- [x] 1.1 量化 5 条低成本簇一起改的连锁（4 处 X3 + 3 处 X1 + 5 个 J10 目标），
  确认逐条改契约不可零连锁；验证：临时改动逐字回退。
- [x] 1.2 试点「移包到 `/tcpsession/`」：第 3 步仅报 `STALE`（销项信号），
  第 14/17/4 步零违规；验证：临时改动逐字回退，`git status` 零残留。

## 2. 落地销项

- [x] 2.1 移包、补 14 个 handler 类型 import、4 个引用文件 FQN 同步；
  验证：`mvnw.cmd -pl scene-server -am test-compile -DskipTests` exit=0。
- [x] 2.2 销项基线 1 条；验证：第 3 步 `allowlist=8 violations=0 stale=0`。
- [x] 2.3 同步 3 处形态锁（语义锁计数锁 / 路径常量 / 单轨例外路径）；
  验证：`check_di_single_track.py --self-test` cases=11 failed=0，
  `-Dtest=*ContractTest` 通过。

## 3. 验收

- [x] 3.1 `python scripts/ci/check_all.py` 全 20 步 `ALL CHECKS PASSED`；
  `mvnw.cmd -q test` 全库 exit=0；`openspec validate --changes --strict` 与 `--specs` 通过。
- [x] 3.2 第 3 步 16 条 / 第 13 步 8 条 calls=10 / 第 14 步 1 条 /
  第 15-20 步计数零变化；5 个 `.proto` 与只读外部源码零改动，不适用知识库回写。
- [x] 3.3 change 归档并本地提交（未 push），归档说明登记 D3 剩余 8 条路径分类。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出 commit hash。

## 4. 归档说明（2027-01-02）

- 第二种零连锁销项样板：`VirtualThreadServerFramework` 移包到 `common/tcpsession/`
  使 `scope_of()` 判 tcpsession，保留 `TcpSessionController` 契约族；规则 7 基线 9 → 8。
- 与 `align-goods-contract-scope` 的「成对改契约」互补；选择依据见 design.md D1
  （改契约会新增 2 个无法登记的 J10 目标）。
- 形态锁同步清单见 design.md D2；`RUNTIME_OWNER_CREATIONS` 集合大小 22 不变。
- 剩余 8 条路径分类见 design.md D3；全 20 步 `ALL CHECKS PASSED`、
  全库 `mvnw.cmd -q test` exit=0、`openspec validate --specs` 通过。

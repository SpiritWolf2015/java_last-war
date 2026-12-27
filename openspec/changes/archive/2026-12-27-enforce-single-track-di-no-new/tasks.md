# Tasks（里程碑 B / M2-1）

- [x] 1.1 新增 `scripts/ci/check_di_single_track.py`（六类契约 + 构造边检出 + `--self-test`）。
- [x] 1.2 新增 `scripts/ci/di_single_track_allowlist.txt` 只减不增基线，登记 201 条存量。
- [x] 1.3 接入 `check_all.py` 第 18 步，同步 9 处语义锁 `/17`→`/18` 断言。
- [x] 1.4 新增 `DiSingleTrackContractTest` 源码语义锁。
- [x] 1.5 执行点注入：config.yaml / change-review.js / 四个 agent /
  `禁止手写进程级单例.md` / 检查项 25。
- [x] 1.6 验证：全 18 步 exit=0、语义锁定向测试、全库测试、openspec validate --strict；
  同步 delta 到主 spec、归档并本地 commit（未 push）。

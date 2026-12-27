# Tasks（里程碑 A / M1-1）

- [x] 1.1 新增 `scripts/ci/check_cross_family_pojo_access.py`（X1/X2/X3 + `--self-test` 具名真红）。
- [x] 1.2 新增 `scripts/ci/cross_family_pojo_access_allowlist.txt` 只减不增基线并登记实测存量。
- [x] 1.3 接入 `check_all.py` 第 17 步，同步 8 处语义锁 `/16`→`/17` 断言。
- [x] 1.4 新增 `CrossFamilyPojoAccessContractTest` 源码语义锁。
- [x] 1.5 执行点注入：config.yaml / change-review.js / 四个 agent / 规则 4.2.3 / 检查项 24。
- [x] 1.6 验证：全 17 步 exit=0、语义锁定向测试、全库测试、openspec validate --strict；
  同步 delta 到主 spec、归档并本地 commit（未 push）。

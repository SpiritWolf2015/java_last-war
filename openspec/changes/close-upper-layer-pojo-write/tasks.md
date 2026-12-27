# Tasks（里程碑 A / M1-3）

- [ ] 1.1 订正 `check_cross_family_pojo_access.py` 的 X2 判据（类级字段 + new + mutator，
  局部只读数据流合法），补 4 个具名真红自测用例。
- [ ] 1.2 同步 `CrossFamilyPojoAccessContractTest` 语义锁、规则 4.2.3 / config.yaml /
  check_all 注释口径，按新判据重生成基线。
- [ ] 1.3 收口 63 处 `new` 本族 pojo：新增值对象工厂 dao 与 ProcessPojo 工厂入口，
  替换调用点，编译 + 定向测试 + 第 17 步验证。
- [ ] 1.4 收口 89 处 pojo 状态变更调用：新增按 pojo 分组的具名写入 dao，
  替换调用点，编译 + 全库测试 + 第 17 步验证。
- [ ] 1.5 销 X2 写入类基线条目至零（剩余 19 处类字段留后续子批）；
  验证全 18 步、`./mvnw -q test`、`openspec validate --strict` / `--specs`；
  同步 delta 到主 spec、里程碑 tasks 1.3 勾选、归档并本地 commit（未 push）。

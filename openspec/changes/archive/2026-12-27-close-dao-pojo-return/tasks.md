# Tasks（里程碑 A / M1-2）

- [x] 1.1 订正 `check_cross_family_pojo_access.py` 的 X1 判据（public/protected + 异族 pojo），
  补 3 个具名真红自测用例。
- [x] 1.2 同步 `CrossFamilyPojoAccessContractTest` 语义锁与规则 4.2.3 / config.yaml 口径，
  重生成基线。
- [x] 1.3 删除 `GridNavMap.getStaticTriBlockDir`（零调用点）。
- [x] 1.4 `UserNetRegistry.getUserNetInfo` 改为具名查询入口，
  同步 `EnhancedBattleSessionManager` / `BattleMessageOutbound` 与测试调用点。
- [x] 1.5 销 X1 基线条目至零；验证全 18 步、全库测试、openspec validate --strict；
  同步 delta 到主 spec、归档并本地 commit（未 push）。

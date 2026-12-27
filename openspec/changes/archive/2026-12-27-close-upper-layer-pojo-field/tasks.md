# Tasks（里程碑 A / M1-3b）

- [x] 1.1 订正 `check_cross_family_pojo_access.py` 的 X2 类级字段判据（FQN 解析 +
  enum 豁免），补 3 个具名真红自测用例。
- [x] 1.2 同步 `CrossFamilyPojoAccessContractTest` 语义锁、规则 4.2.3 / config.yaml 口径，
  按新判据重生成基线。
- [x] 1.3 按 A9 删除 3 个零生产引用行为类与 `MoveManagerTest`，
  销 `thread_ownership_contract_scope_allowlist.txt` 2 条 STALE 条目。
- [x] 1.4 里程碑 D3 / tasks 追加 M1-3c `close-battle-scope-state-field`（剩余 7 处
  @BattleScope 图注入运行态），基线重算至 29 条。
- [x] 1.5 验证全 18 步、`./mvnw -q test`、`openspec validate --changes --strict` / `--specs`；
  同步 delta 到主 spec、里程碑 tasks 1.3b 勾选、归档并本地 commit（未 push）。

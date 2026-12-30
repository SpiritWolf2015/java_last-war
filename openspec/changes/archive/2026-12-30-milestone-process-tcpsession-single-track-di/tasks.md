# Tasks（里程碑纲要）

本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档；每个子 change 归档后勾选对应项。

## 0. 实施前实证复核

- [x] 0.1 实测 159 个实现类中 18 个带 `@Inject`、装配 / 非装配手写 new 分布，
  确认 `NO_NEW_LAYER_CONTRACTS` 只含 InBattle 三层、283 点口径含装配文件手写 new。
- [x] 0.2 复核 Dagger 图解环先例（`BattleGraphInitializer` 后置 bind）与语义锁计数断言。

## 1. 子 change 清单

- [x] 1.1 M2-1 `enforce-single-track-di-no-new`：判据扩展 + 具名例外 +
  只减不增基线 + 语义锁 + 六处执行点注入。
- [x] 1.2 M2-2 `wire-common-di-single-track`：common 模块装配期 new 收敛。
- [x] 1.3 M2-3 `wire-central-scene-di-single-track`：central / scene 模块装配期 new 收敛。
- [x] 1.4 M2-4 `wire-minor-modules-di-single-track`：其余 5 个模块装配期 new 收敛。
- [x] 1.5 M2-5 `close-runtime-di-exceptions`：运行期动态实例收口到具名承载者并销项
  （24 个子批，末批 `2026-12-30-close-final-di-exceptions` 把基线 4 → 0）。
- [x] 1.6 M2-6 `finalize-single-track-di`：基线清零、纯全量硬门禁、
  同步 `single-track-di-closure` 主 spec、归档本里程碑。

## 2. 验收判据

- [x] 2.1 全库两族 controller/service/dao 的手写 `new` 违规数为 0
  （具名例外按有限集合登记且只减不增），第 4 步 `--enforce-no-new` 为纯全量硬门禁。
- [x] 2.2 `check_all.py` 全 18 步 exit=0、`./mvnw -q test` 全库通过、
  `openspec validate --strict` 与 `openspec validate --specs` 通过。
- [x] 2.3 5 个 `.proto` 与只读外部源码零改动；第 3 步 16 条 / 第 13 步 8 条 /
  第 14 步 refs=159 / 第 15、16、17 步保持绿。
- [x] 2.4 本里程碑 change 目录移至 `openspec/changes/archive/` 并本地提交（未 push）。

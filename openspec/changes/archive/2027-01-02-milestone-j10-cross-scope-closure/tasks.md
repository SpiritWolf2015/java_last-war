# Tasks（里程碑纲要）

本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档；每个子 change 归档后勾选对应项。

## 0. 实施前实证复核

- [x] 0.1 实测 45 条基线分类、`readonly_reasons()` 缺口分布、
  `readonly-cross-scope-targets` 与 `UnitConfigManager` 两条收口先例。
- [x] 0.2 复核 `check_thread_ownership_no_lock.py` 第 3 步的
  `CONTRACT_SCOPE_CHANGED` 判定与 `STALE_COUNTS` 同步下调口径。

## 1. 子 change 清单

- [x] 1.1 J10-1 `readonly-cross-scope-final-targets`：11 个只差 `final` 的目标只读化，
  基线 45 → 34。
- [x] 1.2 J10-2+ 契约作用域对齐 / 只读快照化 / command 通道收口，按类分批销项
  （进度：J10-2 销 5 条、J10-3 销 1 条、J10-4 销 3 条、J10-5 销 1 条，
  第 3 步基线 22 → 12；32 处异族调用已收口到 dao 具名入口，
  剩余 12 条多为需先收口调用方的大 pojo。
  J10-6 用 5 个无契约窄接口收口小扇入目标，第 14 步基线 34 → 29；
  J10-7 用 4 个窄接口收口双向 / 会话管理器目标，第 14 步基线 29 → 26；
  J10-8 对齐 PassiveSkillManager 契约并复用既有窄接口，第 14 步基线 26 → 24、
  第 3 步基线 12 → 11；J10-9 复用 / 拆分窄接口收口 PlayerRegistry，
  第 14 步基线 24 → 23；J10-10 用 3 个派生具名窄接口收口三个单位逻辑 service，
  第 14 步基线 23 → 20；J10-11 收口 BattleService 编排入口并删死字段，
  第 14 步基线 20 → 19；J10-12 把 3 个配置管理器改造为构造期
  `Map.copyOf` 只读快照，第 14 步基线 19 → 16；J10-13 第二批 2 个多表
  配置管理器逐层归一化并保持有序语义，第 14 步基线 16 → 14；
  J10-14 通用野怪配置只读快照化，第 14 步基线 14 → 13；
  J10-15 用无契约 `ProcessConfigSource` 收口 `BattleConfigLookupImpl`
  20 条跨族引用，第 14 步基线 13 → 11；J10-16 最小只读查询面收口
  下发型配置管理器余项，第 14 步基线 11 → 9；J10-17 换无契约窄接口收口
  `UnitCapabilityProvider`，第 14 步基线 9 → 8；J10-18 收口每单位技能 / 状态管理器，
  第 14 步基线 8 → 6；J10-19 工厂上下文方法参数化收口
  BattleCapabilityBundle，第 14 步基线 6 → 5；J10-20 无契约坐标视图隔离 Position，
  第 14 步基线 5 → 4；J10-21 状态视图收口 BattleInfo，
  第 14 步基线 4 → 3；J10-22 无契约存储收口 Passive 配置表，
  第 14 步基线 3 → 1，仅剩 `GameUnit|11|4|owner-thread-writable` 合法登记）。
- [x] 1.3 基线收敛到只剩 `owner-thread-writable` 合法登记（或转纯全量硬门禁），
  同步 `cross-scope-di-immutability` 主 spec、归档本里程碑。

## 2. 验收判据

- [x] 2.1 第 14 步 `violations=0`，基线 45 → 1（仅 `GameUnit|11|4|owner-thread-writable`），
  `refs=129 targets=39`，均低于起批 `159 / 55`。
- [x] 2.2 `check_all.py` 全 19 步 exit=0、`mvnw.cmd -q test` 全库测试通过、
  `openspec validate --changes --strict` 与 `--specs` 通过。
- [x] 2.3 5 个 `.proto` 与只读外部源码零改动；第 3 步 11 条（自 16 只减不增）/ 第 13 步 8 条 /
  第 15、16、17、18、19 步保持绿。
- [x] 2.4 本里程碑 change 目录移至 `openspec/changes/archive/` 并本地提交（未 push）。

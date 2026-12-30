# Tasks（里程碑 B / M2-5 第十五个子批）

- [x] 1.1 按第 14 步的族 / 只读形态逐条归类剩余 26 条，确认 3 条可按同族 /
  发布后只读形态收口且不新增跨族引用（design Context）。
- [x] 1.2 `SkillManager` 删 2 参兼容构造、4 参构造去掉兜底 `new`，
  5 个单测调用点显式提供配置表。
- [x] 1.3 `PassiveSkillManager` 构造去掉兜底 `new`，字段注释同步订正。
- [x] 1.4 `GridNavMapFactory|GridNavMap` 按第九批四条判据完成 A 类论证，
  具名例外 21 → 22 并同步真红与 S19 计数锁；基线销 3 条（26 → 23）。
- [x] 1.5 主 spec 新增 S30 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

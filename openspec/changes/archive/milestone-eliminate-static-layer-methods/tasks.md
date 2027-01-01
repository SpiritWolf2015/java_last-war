# Tasks（里程碑纲要）

本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档；每个子 change 归档后勾选对应项。

## 0. 实施前实证复核

- [x] 0.1 实测 88 个四层类 / 795 个 static 方法分布，确认 Controller 与
  TcpSession 族零命中、`static` 字段 / 常量 / 嵌套类型不在判定面。
- [x] 0.2 复核 Dagger scope、`check_cross_scope_dependency.py` 只减不增基线
  与第 18 步单轨门禁对实例注入的约束。

## 1. 子 change 清单

- [x] 1.1 S-0 `enforce-no-static-layer-methods`：判据脚本 + 第 19 步 +
  只减不增基线 + 语义锁 + 六处执行点注入。
- [x] 1.2 S-1+ 按类分批把 static 方法改实例方法 + DI 注入，逐批销项
  （进度：S-1 销 1 条、S-2 销 12 条、S-3 销 2 条、S-4 销 5 条、S-5 销 1 条、
  S-6 销 2 条、S-7 销 3 条、S-8 销 13 条、S-9 销 4 条、S-10 销 2 条、S-11 销 2 条、S-12 销 1 条、S-13 销 1 条、S-14 销 1 条、S-15 销 1 条、S-16 销 2 条、S-17 销 2 条、S-18 销 2 条、S-19 销 2 条、S-20 销 1 条、S-21 销 1 条、S-22 销 1 条、S-23 销 1 条、S-24 销 3 条、S-25 销 3 条、S-26 销 2 条、S-27 销 3 条、S-28 销 2 条、S-29 销 4 条、S-30 销 1 条、S-31 销 2 条、S-32 销 2 条、S-33 销 1 条、S-34 销 2 条，
  基线 88 → 0、795 → 0）。
- [x] 1.3 基线清零、转纯全量硬门禁、同步 `no-static-layer-methods` 主 spec、
  归档本里程碑。

## 2. 验收判据

- [x] 2.1 全库九类契约的 controller/service/dao 手写 `static` 方法数为 0
  （具名例外按有限集合登记且只减不增），第 19 步为纯全量硬门禁。
- [x] 2.2 `check_all.py` 全 19 步 exit=0、`./mvnw -q test` 全库通过、
  `openspec validate --strict` 与 `openspec validate --specs` 通过。
- [x] 2.3 5 个 `.proto` 与只读外部源码零改动；其余 18 步计数保持绿。
- [x] 2.4 本里程碑 change 目录移至 `openspec/changes/archive/` 并本地提交（未 push）。

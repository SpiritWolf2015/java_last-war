# Tasks（S-12 第十二批）

- [x] 1.1 修正去 static 后 readonly 筛选口径，回退 4 类误判批次。
- [x] 1.2 `ProcessConfigFactoryDao` 改实例方法 + `final`，7 处调用点改实例形式。
- [x] 1.3 3 个调用方注入、2 个工厂 impl 构造适配、兼容构造置 null，销 1 条基线。
- [x] 1.4 全 19 步 / 全库测试 / `openspec validate` 通过。

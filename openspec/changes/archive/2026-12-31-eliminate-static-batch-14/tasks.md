# Tasks（S-14 第十四批）

- [x] 1.1 实证 `GameUnitNotifyService` 簇的跨族非只读阻塞与既有 `@Provides` 绑定先例。
- [x] 1.2 新增 `GameUnitNotifyAccess` 窄接口，目标类实现接口并去 `static`。
- [x] 1.3 `BattleCapabilityModule` 加 `@Provides @BattleScope` 绑定，
  2 个调用方切换窄接口类型、24 处调用点与 3 处创建点适配，销 1 条基线。
- [x] 1.4 全 19 步 / 全库测试 / `openspec validate` 通过。

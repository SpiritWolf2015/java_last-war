# Tasks（S-16 第十六批）

- [x] 1.1 实证两簇调用面、既有跨族引用与 main 创建点。
- [x] 1.2 新增 2 个窄接口，目标类实现接口并去 `static`（14 方法），
  `BattleCapabilityModule` 加 2 条绑定、`NpcService` 注入 `BattlePojoAccess`。
- [x] 1.3 9 个调用方切换窄接口、29 处调用点与创建点适配；
  既有 8 个持有者一并切换，`createListener` 改传字段名，销 2 条基线。
- [x] 1.4 全 19 步 / 全库测试 / `openspec validate` 通过。

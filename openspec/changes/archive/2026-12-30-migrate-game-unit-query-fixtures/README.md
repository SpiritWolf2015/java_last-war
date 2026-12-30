# migrate-game-unit-query-fixtures（里程碑 B / M2-5 第二十二个子批）

新增 `QuerySupport.unitQuery()` 夹具并统一 622 处测试创建入口，
`GameUnitQueryService` 预埋后置 `bindAccessFallback(...)`，
`BattleGraphInitializer` 构造期绑定图内回退服务。
本批是夹具先行迁移铺路批次，单轨基线仍 10 条；
6 条静态兜底收口与 44 处静态形式调用点的实证结论见 design.md。

# Convert Static Service Classes to Utils

## Why

`scene-server` 中 41 个 `implements InBattleService` 的类不含任何实例方法，全部是
`public static` 方法（合计 276 个），另有 7 个混合类把少量 `public static` 方法混进
本来以实例方式工作的 service。这种"挂 Service 名与四层契约、实为静态工具类"的形态
违反 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 的四层契约语义：
静态函数应只放在与游戏业务无关的 `XxxUtils` 工具类里，controller / service / dao
类里禁止有静态函数（静态常量字段除外）。

该写法源于 `lombok-pojo-batch-d-inheritance` 等贫血化批次把 POJO 方法机械迁成
`XxxService.method(RECV, ...)` 静态调用，design 里已记录其代价：静态调用无法被
Mockito stub，测试被迫大改造。

## What Changes

- 41 个类统一改名为 `XxxUtils`，去掉 `implements InBattleService` 与对应 import；
  方法体一字不动，静态函数全部归入 Utils 工具类，四层契约实现类里不再有静态函数。
- 全库 `src/main/java` 与 `src/test/java` 同步替换类名 token（单词边界、字节级，
  保持行尾），共 3042 处 / 267 个文件。
- `scripts/ci/hotswap_shape_allowlist.txt` 中 13 条改名前的存量违规路径替换为新路径，
  保证"存量搬家"仍受豁免、清单不产生孤儿条目。
- 不改任何方法体、不动 DI 装配图、不改调用语义。

## Impact

- 纯结构重构，零行为变更；`scene-server` 全量测试 1148 例通过。
- 去掉契约后这些类不再被 `BattleLayerContractTest` 的 service 层清单扫描，
  契约测试 40 例复核通过。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节**不同步对应服务器知识库**。
- 无新增可观察行为，不写 delta spec。

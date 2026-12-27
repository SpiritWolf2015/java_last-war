# Design

## Context

X3 836 处：782 处 pojo getter / setter 调用、39 处 new 异族 pojo、13 处词法误报、2 处 InBattleService 碰 ProcessPojo。
宿主几乎全是 `scene-server/process/` 的 ProcessService，接收者是 InBattlePojo。

## Decisions

### D1 X3 判据精确化

`declared_vars` 全文件覆盖会让同名变量在不同方法里的类型互相污染。X3 判据 SHALL
只在「接收者类型是该 pojo 且方法名在该 pojo 或继承链上真实存在」时计入；
Lombok @Getter/@Setter/@Data 生成的访问器由字段与注解静态推导（与 P3/T3 同源）。
补 `X3_UNKNOWN_METHOD_GREEN` / `X3_KNOWN_METHOD_TRUE_RED` 具名真红。

### D2 dao 具名入口形态

- 14 个 `ProcessXxxQueryDao`（`scene-server/process/dao`，`ProcessDao`）提供与 pojo
  访问器同名的静态具名入口，首参为 pojo，dao 内部委托访问器；dao 不持有 pojo 字段、
  方法签名不含函数式参数、返回异族 pojo 的方法不生成（X1）。
- `BattleValueFactoryDao`（`InBattleDao`，`battle/world`）返回同族 pojo 的构造入口，
  按 M1-2 D1 属合法同族数据源形态，承接 `new` 异族 pojo。
- 调用点 `<var>.<method>(` 替换为 `<Dao>.<method>(<var>, ...)`，
  `new <Pojo>(` 替换为工厂具名入口；替换后接收者是 Dao 类名，不触发 X2 / X3 / P2 / J7。

### D3 批次

M1-4 前 3 大文件、M1-5 后 4 大文件、M1-6 其余 15 文件、M1-7 收尾转纯全量硬门禁。

## Architecture Principles Compliance

A2 / A4 / A6 / A9 / A10 满足；检查项按 `openspec/architecture-principles.md` 走查。

# Design（夹具先行迁移铺路）

## Context（实证）

第二十一批 design D3 实证：`GameUnitQueryService` 的 3 个静态能力域入口
若直接去掉 `new` 兜底，622 处测试直接 `new GameUnitQueryService()` 且使用
无 session 的 `GameUnit`，全库测试报 `9 failures / 144 errors`（能力域返回
null 后的 NPE）。根因是历史语义依赖「无 session 时 `new` 一份无状态 service
兜底」，而 `BattleUnitAccessFallbackService` 已由图注入同三个能力域 service
并提供等价的 `getXxxAccess(GameUnit)` 实例方法。

本批按用户指定的「夹具迁移」范围，**先统一测试创建入口并预埋后置 bind**，
不动 3 个静态方法与其 6 个 `new` 兜底，因此单轨基线仍 10 条。
收口留给下一子批，SHALL NOT 在夹具未就绪时先删兜底。

## Decisions

### D1 统一测试夹具创建入口

`QuerySupport` 新增 `unitQuery()`：`new` 一个
`GameUnitQueryService` 后调用 `bindAccessFallback(access())`。
`access()` 内的三个能力域 service 与历史静态兜底 `new` 出的无状态
service 同源（测试代码不在第 18 步判定面），语义等价。

92 个测试文件共 622 处 `new GameUnitQueryService()` 统一机械替换为
`QuerySupport.unitQuery()`，79 个文件补 `QuerySupport` import。
`QuerySupport.java` 自身的夹具构造保持 `new`（否则递归）；
生产代码 `DefaultHatePolicy` 的字段初始化保持 `new`（它只用
`isHero` / `isNPC` / `isSoldier` 静态查询，不取能力域）。

### D2 预埋后置 bind（本批不改变静态方法语义）

- `GameUnitQueryService` 加私有字段 `accessFallback` 与
  `bindAccessFallback(BattleUnitAccessFallbackService)`（**方法参数**，
  `check_cross_scope_dependency.py` 的 `cross_refs()` 只统计字段 / 构造参数，
  因此不新增跨族引用）；保留 `@Inject` 无参构造与 3 个 `static` 能力域入口，
  本批静态方法仍按原语义取 `unit.getBattleSession()` 或 `new` 兜底。
- `BattleGraphInitializer`（无契约族）的 `@Inject` 构造加
  `GameUnitQueryService gameUnitQueryService` 参数，构造期调用
  `gameUnitQueryService.bindAccessFallback(graphBattleUnitAccessFallbackService)`，
  复用既有后置 bind 解环先例。

由于静态方法不读 `accessFallback`，本批全库测试语义与迁移前逐字一致；
下一子批把 3 个入口改为实例方法并委托 `accessFallback.getXxxAccess(unit)`
时，622 处夹具已全部带图构造的回退服务，SHALL NOT 再出现 D3 的 NPE 扩散。

### D3 44 处静态形式调用点的实证结论（本批回退）

本批曾同步把 11 个生产文件共 44 处
`GameUnitQueryService.getXxxAccess(unit)` 静态形式调用点改为
`unit.getBattleSession()`，并把 3 个入口改实例委托。全库测试报
`9 failures / 126 errors`，错误全部是
`GameUnit.getBattleSession()` 为 null 后的 NPE
（`BattleCapabilityBundle.activate` / `stopMove` / `changePersonalCp` 等），
集中在 Sight* 系列等约 60 个用 standalone 单位的测试。

结论：这 44 处调用点**不能**简单改成 `unit.getBattleSession()`；
其中 13 处在 `GoodsSlotTable`、3 处在 `HeroAutoAttackService`（可同族注入
`GameUnitQueryService`），但 18 处在 `BattleUnit*Service` / `DamageService`
（`ProcessService`，注入 `InBattleService` 会触发 REFS_INCREASE），
其余 10 处在无注入点的运行期值对象。下一子批 SHALL 先设计这些调用点的
实例可达路径（窄接口 / 方法参数 / 工厂下传），再收口 6 条基线，
SHALL NOT 靠造平行无契约能力域实现或扩 `RUNTIME_OWNER_CREATIONS` 绕过。
本批已完整回退该部分代码与基线改动。

### D4 门禁口径

- 第 18 步：`hits=10 / allowlist=10 / violations=0`，基线只减不增且本批零销项。
- 第 4 步无新增 `inject@` 锚点；第 14 步跨族引用零变化。
- 编译期图由 `mvnw.cmd -pl scene-server -am test-compile` 的 Dagger
  注解处理器校验新增构造参数可解析；全库测试验证 622 处夹具迁移后的语义。

### D5 后续路径

下一子批按 D3 结论处理 44 处调用点后收口 6 条（10 → 4）；
剩余 4 条为 `RobotBtUtil` 2 条、`SightSystem|SightNotifyService`、
`BattlePlayerRuntimeService|PlayerRegistry`，可复用本批夹具先行思路。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：夹具单点收口、后置 bind 不新增跨族字段、
基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
新增方法属 P1 结构变更，发布走停服更新，不作 hotfix patch。

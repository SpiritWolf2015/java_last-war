# Design（入场状态广播顺序）

## D1 顺序偏差与修法

`BattleService.enterInProgress` 原顺序：

1. `BattleInfoUtils.setStatus(battle, IN_PROGRESS)`
2. `battle.setStartTime(now)`
3. `broadcastBattleStateChange(battle, IN_PROGRESS, 0)` ← state=3 先发
4. `bootstrapBattleWorldIfNeeded(battle, reason)`（14 个静态建筑 + 6 个英雄 + 全部快照，末尾 `:1117` 才 `broadcastToBattle(GOAppear)`）
5. `session.startBattle()`

C++ `CSSBattle::CheckLoadingTimeOut`（`SSBattle.cpp:302-442`）顺序：

1. `LoadMapConfigNpc()`（`:327`）
2. 座位循环创建英雄并逐座位 `pcHero->OnAppearInSight(cTempUserMap)`（`:428-436`）
3. `SetBattleState(eSSBS_Playing)`（`:438`）→ `BroadMsgToGC(BattleStateChange)`（`:160`）

客户端 `eBS_Playing` 分支关掉 loading 遮罩后摇杆可拖，而 `LocalPlayer` 只在 GOAppear 到达后建立。因此 C++ 的"GOAppear 先、state=3 后"保证摇杆可拖时 `LocalPlayer` 已存在；Java 的相反顺序造成 7.36 秒空窗。

修法：把第 3 步移到第 4 步之后（bootstrap 完成后才广播 IN_PROGRESS），并加一条 bootstrap 总耗时 INFO 日志。不改变 `battle` 状态写入时机（`setStatus` 仍在 bootstrap 之前，供 `bootstrap` 内部判定），也不改 GOAppear 组包内容。

`bootstrapBattleWorldIfNeeded` 内部 7 秒的构成（本次日志实证）：`18:59:40.827` 广播 state=3 → `18:59:42.120` 首个静态建筑初始化（1.29s）→ `18:59:42.597` 建筑完成 → `18:59:48.047` 首个英雄（5.45s 静默）→ `18:59:48.073` bootstrap done → `18:59:48.188` GOAppear 到达客户端。逐行核对 bootstrap 全为纯内存操作（配置管理器均启动期加载、`loadMapConfigNpc` / `heroTypeAssigner.assign` / `calcHeroSpawn` / `initHeroRuntime` 无 sleep/wait/IO），剩余延迟属 JVM 层，靠新增耗时日志在下一局实证，本轮不猜测、不改入场语义去压缩它。

## D2 与上一轮结论的关系

上一轮把 89 个 NRE 归为"客户端固有缺陷、Unity 只读不可改"，并写入归档 change `2026-12-09-fix-battle-client-downlink-errors` 的 design.md D4。用户实证推翻该定性：本轮**不改客户端**即可消除窗口，属"联调/考古推翻既有理解"，按移植文档沉淀规则需在 ss 知识库追加订正段落（只增不改，不重写历史结论）。

## Architecture Principles Compliance

逐条核对 `openspec/architecture-principles.md` 检查清单 1-20：

1. SRP：`enterInProgress` 仍是"状态切换 + 一次性 bootstrap + 启动 tick"的统一入口，只调整语句顺序。满足。
2. OCP：不新增类/接口，通过既有方法顺序修正实现。不适用。
3. LSP：无子类/父类替换关系变化。不适用。
4. DIP：未新增依赖方向。不适用。
5. ISP：未新增/修改空标记契约。不适用。
6. LoD：仍调用本服务既有私有方法，不跨层访问。满足。
7. CARP：无继承关系变化。不适用。
8. A1 / `BattleSession`：未改 `BattleSession`，battle 线程边界不变。满足。
9. A2：未新增 `static INSTANCE` / `getInstance()` / Spring 注解 / 容器反查。满足。
10. A3：未起虚拟线程。不适用。
11. A4：未为配置/服务发现加静态兜底或静默降级。满足。
12. A5：未改共享连接路由，消息 ID 归属不变。满足。
13. A6：对齐 C++ `CheckLoadingTimeOut` 顺序，未照抄 C++ 无调用点的死代码；D2 记录对上一轮错误定性的订正。满足。
14. A7：未改 battle 内 ID 生成（`nextSummonObjGuid` 等）。不适用。
15. A8：未改 msgpack / 两种线格式。不适用。
16. A9：只写 `java_last-war`，C++ / Unity 全程只读。满足。
17. A10 一文件一主体：新增测试无嵌套类型/匿名类/lambda/switch；`src/test` 豁免范围内。满足。
18. A10 P1/P5/P6：仅调整既有方法体内语句顺序 + 新增一条日志语句，无新增/删除方法、字段、接口、枚举与 `extends`/`implements` 变更；本次随停服更新发布。满足。
19. A10 / J1~J4：未新增 `static final` 常量、四层后缀类、契约声明或 `transient`；`check_layer_hygiene.py` 全量 0 违规。满足。
20. 规模规范：未新增类/方法超 2000/200 有效行；`check_java_size.py` 全量 0 违规。满足。

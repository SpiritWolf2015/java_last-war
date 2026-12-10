# Design（BattleBaseInfo 来源与建战时序）

## D1 时序偏差与修法

Java 现状（`MatchmakingService.createBattle`，`:385-412`）：

1. `sendCreateBattleToScene(...)` 发 `CSToSS.CreateBattle` 到 SS（异步，SS 侧另起建战流程）
2. `registerBattleSnapshot` / `setBattleType` / `markPlayersAsync`
3. `buildBattleSeatPosInfo`
4. 逐玩家 `sendBattleBaseInfo(...)`（**CS→Gate 的 msg 8**）＋ `sendBattleSeatPosInfo(...)`（msg 9）

C++ 时序：

1. `CCSBattle::Start()`（`CSBattle.cpp:123-180`）：逐玩家 `PostMsgToGC(BattleSeatPosInfo)`（msg 9）＋ `PostMsgToSS(CSToSS.CreateBattle)`
2. `CSSBattleMgr` 收到建战请求、建战成功后（`SSBattleMgr_CSMsg.cpp:262-280`）：`PostMsgToCS(CreateBattleResponse)`，然后由 **SS** `PostMsgToGCLIULU(GSToGC.BattleBaseInfo, ...)`（msg 8）给每个真人
3. GS `OnMsgFromSS`（`GSKernel_MainThread_SSMsgHandler.cpp:19-32`）在转发 msg 8 时登记 `m_User2SSInfoMap[n32GcNetID] = piSSInfo`
4. 客户端 `OnNetMsg_NotifyBattleBaseInfo`（`CGLCtrl_GameLogic_MsgHandler.cs:3439-3461`）发 `AskEnterBattle(16386)`；GS 按 `m_User2SSInfoMap` 路由到正确 SS

Java SS 侧的正确链路已存在且顺序无误（`BattleMessageService`）：逐玩家 `updateUserNetInfo`（`:126-134`）→ `addPlayerToBattle`（`:155`）→ `startBattle`（`:168`）→ 循环 `sendBattleBaseInfo`（`:169-171`）→ `sendCreateBattleResponse`（`:173`）。msg 8 发出时 `(gsid,gcnid)` 已可解析，故 `ReportGCMsgHandler.resolveGuidByNetInfo` 必然成功。

同样的自造下行还有第二处：`GuideBattleCreationService.create`（`:197-201`）在 `sendCreateBattleToScene` 之后对客户端 `sendBattleBaseInfo` + `sendBattleSeatPosInfo`，其私有方法 `sendBattleBaseInfo`（`:335-344`）构造 `CSToGS.OrderPostToGC`(24581) 的 msg 8。C++ `cpp_lastwar/CentralServer` 全库 `BattleBaseInfo` 零命中，且引导战同样走 `CCSBattle::Start()`，故该处同属偏差、同属竞态来源，必须一并删除，否则 spec 的「msg 8 唯一归属 SS」不成立。

修法：两处都删除 `sendBattleBaseInfo` 调用与该私有方法，只留 msg 9。`createBattle` / `create` 的其余步骤、`sendCreateBattleToScene` 的组包与选实例逻辑、`registerBattleSnapshot` / `markPlayersAsync` 全部不动。这样 `NotifyBattleBaseInfo`(8) 在 Java 侧只有 SS 一个来源，客户端首次 `AskEnterBattle` 必然晚于 SS 建战与 netinfo 登记，无需重试。

## D2 与上一轮结论的关系

上一轮 change `fix-battle-client-downlink-errors` 把 `ReportGCMsgHandler` 的 `cannot resolve guid by netinfo` 从 WARN 降为 INFO，措辞是"竞态：客户端 AskEnterBattle 可能早于 CS->SS CreateBattle 登记 netinfo 到达 / 回 AskRet(2) 让客户端重试即可（实测 254ms 后重试成功）"。本轮从源头消除该竞态后，这条描述不再成立：正常时序下该分支不应出现，若出现说明 msg 8 又被人从 CS 侧提前下发或 netinfo 登记被破坏。故恢复 WARN 并改写注释为防御性兜底；`AskRet(2)` 保留，对齐 C++ 分发层"未解析出用户则消息不入 battle"的语义。

按 `.codebuddy/rules/Java代码格式规范.md` 规则 29（改代码必须同步改注释），注释与日志级别是本次改动的必要配套，不属范围扩张。

## D3 gate 路由为何不改

C++ 用 `m_User2SSInfoMap` 把"客户端 → 哪个 SS"绑定在来自 SS 的 msg 8 上；Java `SceneMessageForwarder`（`:107-110`）按 `ConnectionServerType.SCENE_SERVER` 转发，无等价映射。这是 Java 服务发现的既有架构（Nacos-only、按服务类型连接），不是本竞态的成因：`18:59:11.207` 第一次 `AskEnterBattle` 已被正确转发到 SS，SS 只因 netinfo 未登记而回 `AskRet(2)`；`18:59:11.464` 第二次成功。补 `m_User2SSInfoMap` 等价物属多实例路由治理，超出本 change 范围，另开 change 处理。

## D4 测试判据

新增 `MatchmakingServiceBattleBaseInfoSourceTest`，沿用 `GuideBattleCreationServiceTest` 的 `MockedStatic<NetUtils>` 手法拦截客户端下行：反射调用 `createBattle` 后捕获全部 `NetUtils.sendMsg(channel, 24581, CSToGS.OrderPostToGC)`，断言 `othermsgid` 不含 `eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE`(8)、含 `eMsgToGCFromGS_NotifyBattleSeatPosInfo_VALUE`(9) 且 `othermsg` 可解析为 `GSToGC.BattleSeatPosInfo`。同时把 `GuideBattleCreationServiceTest` 的 S5 从「下发一份 BattleBaseInfo + 一份座位表」改为「`times(1)`，且 CS SHALL NOT 下发 msg 8」。真红验证：在 `createBattle` 临时恢复 CS 提前下发 msg 8 后，新测试报 `expected: <true> but was: <false>`。

两处删除都使 `GSToGC.BattleBaseInfo` 在 CS 侧的构造点归零；除 proto 常量 / 反序列化配置 / 测试断言外，全库只剩 `BattleMessageService.sendBattleBaseInfo` 一个下发构造点。

## Architecture Principles Compliance

逐条核对 `openspec/architecture-principles.md` 检查清单 1-20：

1. SRP：`createBattle` 仍是"选实例→发建战请求→登记快照→下发座位表"的单一入口，删除一条越界下行后职责更纯。满足。
2. OCP：不新增类/接口，通过删除既有越界调用实现。不适用。
3. LSP：无子类/父类替换关系变化。不适用。
4. DIP：未新增依赖方向。不适用。
5. ISP：未新增/修改空标记契约。不适用。
6. LoD：仍调用本服务既有私有方法，不跨层访问。满足。
7. CARP：无继承关系变化。不适用。
8. A1 / `BattleSession`：未改 `BattleSession`，battle 线程边界与 CS 全局 actor 归属不变。满足。
9. A2：未新增 `static INSTANCE` / `getInstance()` / Spring 注解 / 容器反查。满足。
10. A3：未起虚拟线程。不适用。
11. A4：未为配置/服务发现加静态兜底或静默降级（D3 明确不补路由映射）。满足。
12. A5：msg 8 唯一归属回到 SS，未新增消息 ID 与共用连接路由歧义。满足。
13. A6：对齐 C++ `CCSBattle::Start()` / `SSBattleMgr_CSMsg.cpp:262-280`，删除 Java 自造下行；未照抄 C++ 无调用点的死代码。满足。
14. A7：未改 battle 内 ID 生成。不适用。
15. A8：未改 msgpack / 两种线格式。不适用。
16. A9：只写 `java_last-war`，C++ / Unity 全程只读。满足。
17. A10 一文件一主体：新增测试无嵌套类型/匿名类/lambda/switch；`src/test` 豁免范围内。满足。
18. A10 P1/P5/P6：**删除 `sendBattleBaseInfo` 私有方法属 P1 结构变更**；本次随停服更新发布，不走热更 patch，符合 `JVM热更友好编码规范.md` 3.2 两层口径；`ReportGCMsgHandler` 只改方法体内注释与日志级别。满足。
19. A10 / J1~J4：未新增 `static final` 常量、四层后缀类、契约声明或 `transient`；`check_layer_hygiene.py` 全量 0 违规。满足。
20. 规模规范：未新增类/方法超 2000/200 有效行；`check_java_size.py` 全量 0 违规。满足。

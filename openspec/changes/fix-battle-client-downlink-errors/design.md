# Design（联调报错收口）

## D1 RangeEffect 唯一性

`SightSystem.registerOrUpdateRangeModelInternal` 的 `addSightObject()` 会对每个
可见 sight 的 watcher 调 `onAppearInSight`，随后 `seedRangeToCurrentWatchers()` 又
按 `playerVisibleObjGuids` 判定"新可见"并 `sendRangeAppearToWatchers`。
由于 `addSightObject` 从不写 `playerVisibleObjGuids`，两条路径各发一次，
同一 `uniqueid` 下发 2 次，客户端 `EffectManager.AddEffect` 报 "already exsited"。

修法：让 `addSightObject` 先 `addVisibleObjectForWatcher`（与
`bindChildSightObject:921` 既有惯例一致），仅返回 true 时发 Appear；
`seedRange` 自然只补 `addSightObject` 未覆盖的 watcher（`getWatchersForPosition` /
caster owner）。不改协议、不改 `SightNotifyService`。

## D2 BuffEffect 配置边界

C++ 只有 `CSSSkillEffect_Buf` 发 `BuffEffect`，`effectid` 是
`SSkillModelBufCfg.un32SkillModelID`。Java 侧 `SkillConfigManager.applyEffectCateToConfig`
把非伤害/治疗的 `effectCate` 兜底成 `EffectType.BUFF`（含 `SkillModelAccountCfg`），
`BuffSkillEffect` 因此创建 `BuffInstance`，`buildBuffMsg` 用
`effectConfig.getEffectId()` 下发客户端 Buff 表里不存在的 ID。

修法：`EffectConfig` 增布尔 `skillModelBufCfg`，`toBufEffectConfig` 置位；
`buildBuffMsg` 对未置位的配置返回 null（不下发），保留内部属性修改逻辑。
这等价于 C++ 的"非 Buf 模型不发 BuffEffect"，且不改配置解析语义。

## D3 断连上报

C++ `CGSKernel::OnUserLost` 走 `GSToCS.UserOffLine -> CS -> CSToSS.NotifyUserOffline`，
Java 侧 CS 用户会话表尚未移植，`NotifyUserOfflineHandler` 与 `GSUserOfflineHandler`
都只有接收端。启用既有 `GSToSS.UserOffLine(16388)` + `GSUserOfflineHandler`
（proto / 反序列化器 / handler 均已存在），gate 断连时由
`serverConnectionManager.sendMsg(SCENE_SERVER, ...)` 直接通知 SS，
清 netinfo 并 `submitCommand(MarkBattleUserOfflineCommand)`。
这是与 C++ 链路的**有意偏差**，已在代码注释与 proposal 中显式说明原因。

## D4 日志噪音与 C1 结论

AI 玩家 `usernetinfo` 字段存在但 `gcnid=0`，建战期登记只会打 WARN 并污染
`(gsid,0)` 反向索引；改为 `gsid/gcnid > 0` 才登记。
进战竞态（AskEnterBattle 早于 CreateBattle 约 200ms）由客户端重试覆盖，
C++ 分发层同样要求先解析用户，故只把 WARN 改为带说明的 INFO。

C1 的 89 个 NRE 是 `VirtualStickUI.cs:130` 缺 `LocalPlayer` 判空；
Unity 目录按铁律只读。服务端 18:59:40.827(state=3) 到 48.073(bootstrap done)
的 7.25 秒中，5.45 秒是 `BattleSession-1` 线程静默期，
bootstrap 全为纯内存操作（无 sleep/wait/IO），属运行环境偶发；
提前发 GOAppear 会偏离 C++ `CheckLoadingTimeOut` 一次性入场语义，本轮不改。

## Architecture Principles Compliance

逐条核对 `openspec/architecture-principles.md` 检查清单 1-20：

1. SRP：`addSightObject` 仍只管注册+Appear；`buildBuffMsg` 仍只管组包；`notifySceneUserOffline` 是 GateNettyServer 的单一断连收口。未触及。
2. OCP：通过既有 `EffectConfig` 标记与既有 handler 扩展，未修改已有类的继承结构。满足。
3. LSP：无子类/父类替换关系变化。不适用。
4. DIP：`buildBuffMsg` 依赖 `BuffInstance`/`EffectConfig` 具体类型（既有形态），未新增反向依赖。未触及。
5. ISP：未新增/修改空标记契约接口。不适用。
6. LoD：`SightSystem` 调用自身的 `addVisibleObjectForWatcher`，不跨层访问。满足。
7. CARP：无继承关系新增。不适用。
8. A1 / `BattleSession`：本次未改 `BattleSession`，所有改动均在 `SightSystem` / `SightNotifyService` / `BattleMessageService` / `ReportGCMsgHandler` / `GateNettyServer`，线程边界不变。满足。
9. A2：未新增 `static INSTANCE` / `getInstance()` / Spring 注解 / 容器反查；`GateNettyServer` 复用已注入的 `ServerConnectionManager`。满足。
10. A3：未起虚拟线程，无 `VirtualExecutors` 使用需求。不适用。
11. A4：`serverConnectionManager` 为空时只跳过上报并记日志，未加静态兜底或缩短 Nacos 等待。满足。
12. A5：未改共享连接路由；`GSToSS.UserOffLine` 的 `(GS, 16388)` 归属唯一。满足。
13. A6：D2/D3 均为对齐 C++ 语义；`GSToSS.UserOffLine` 在 C++ proto 中定义但 GS 未发送，Java 侧启用的是既有接收端，未照抄 C++ 无调用点的业务逻辑，偏差已在 D3 说明。满足（含显式偏差）。
14. A7：未改 battle 内 ID 生成，仍用 `nextSummonObjGuid` / `nextUniqueEffectId`。不适用。
15. A8：未改 msgpack / 线格式。不适用。
16. A9：只写 `java_last-war`，C++ / Unity 目录全程只读。满足。
17. A10 一文件一主体：新增 `GateUserOfflineNotifyTest` / `BattleMessageServiceAiNetInfoTest` 各一个顶层类型；新增方法无 lambda / 方法引用 / 匿名类 / switch（`src/test` 的 mock lambda 属既有豁免）。满足。
18. A10 P1/P5/P6：`EffectConfig` 新增字段与 getter/setter、`GateNettyServer` 新增方法、`SightSystem` 改方法体，属新增字段/方法；本次随停服更新发布，SHALL NOT 走 patch 热更（若走 patch 需按 3.2 拆分发布）。已识别并说明。
19. A10 / J1~J4：未新增 `static final` 常量、未新增四层后缀类、未改契约声明、未写 `transient`；`check_layer_hygiene.py` 全量 0 违规。满足。
20. 规模规范：`SightSystem` 等改动文件未新增类/方法超 2000/200 有效行；`check_java_size.py` 全量 0 违规。满足。

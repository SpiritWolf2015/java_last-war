## Requirements

### R1: SS_MapObjConfig.xml 真实数据迁移

`SS_MapObjConfig.xml` 必须包含 C++ 侧 `SMapObjCfg` 中的静态 NPC 数据。

**验收标准**：
- 对于已有地图（如 MapID=1000, 1001, 1002），XML 中包含基地、炮塔、祭坛等静态 NPC 的 `<info>` 条目
- 每个条目包含完整的字段：`ObjIdx`、`ObjTypeId`、`CampId`、`BornCoordinates`、`Orientation`、`Visibility`、`AttackMode`
- `MapObjConfigManager.getInstance().getConfigs(mapId)` 返回非空列表
- `loadMapConfigNpc()` 返回创建的 NPC 数量 > 0

### R2: GSToGC.GameTips proto 编译

`GSToGC.GameTips` protobuf 消息必须编译为 Java 类。

**验收标准**：
- proto 定义中包含 `GameTips` message，字段：`msgid`（required）、`campid`（optional）、`errocode`（optional）
- protobuf 编译生成 `GSToGC.GameTips` Java 类
- `GSToGC.MsgID.eMsgToGCFromGS_GameTips` 常量可用

### R3: broadcastGameTips() 端到端可用

`BattleNotifyService.broadcastGameTips()` 必须从日志占位变为真正的 protobuf 消息广播。

**验收标准**：
- 调用 `broadcastGameTips(TIPS_SUPER_NPC_BORN)` 时，构造 `GSToGC.GameTips` 消息并调用 `session.sendMsgToAllWatcher()`
- `TIPS_SUPER_NPC_BORN = 3`（对齐 C++ `eTips_SuperNPCBorn`）
- 方法调用不抛出编译错误或运行时异常

### R4: 集成测试覆盖

补充集成测试验证数据迁移和 proto 编译后端到端流程。

**验收标准**：
- `loadMapConfigNpc()` 从真实 XML 创建静态 NPC → 验证 NPC 类型、位置正确
- `broadcastGameTips()` 发送的消息结构和 msgId 正确

## 1. SS_MapObjConfig.xml 数据填充

- [ ] 1.1 从 C++ 侧提取 `SMapObjCfg` 数据（源文件、每个 mapId 的静态 NPC 列表）
- [ ] 1.2 将数据转换为 `SS_MapObjConfig.xml` 的 `<info>` 格式填入文件
- [ ] 1.3 验证 `MapObjConfigManager.getInstance().getConfigs(mapId)` 返回正确条数
- [ ] 1.4 验证 `loadMapConfigNpc()` 返回正确的创建数量（通过 `session.registerUnit()` 计数）

## 2. GSToGC.GameTips proto 编译（proto 定义已有，需重新编译）

- [ ] 2.1 运行 `mvn compile -pl common` 重新编译 proto，生成 `GSToGC.GameTips` Java 类
- [ ] 2.2 确认 `GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips_VALUE` 常量可用

## 3. broadcastGameTips() 启用

- [ ] 3.1 更新 `BattleNotifyService.broadcastGameTips()`：移除 `// TODO` 和日志占位
- [ ] 3.2 实现 `GSToGC.GameTips` 消息构造并调用 `session.sendMsgToAllWatcher()`
- [ ] 3.3 验证编译通过

## 4. 集成测试

- [ ] 4.1 测试 `loadMapConfigNpc()` - 从真实 XML 创建静态 NPC，验证 typeId/position/camp 正确
- [ ] 4.2 测试 `broadcastGameTips(TIPS_SUPER_NPC_BORN)` - 验证发送的 proto 消息结构和 msgId
- [ ] 4.3 运行 `mvn clean install` 确认全部测试通过

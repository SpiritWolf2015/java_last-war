## Why

`BattleMapNpcManager` 的骨架代码已完成，但两个关键功能需要外部依赖落地才能端到端运行：1) 静态 NPC（基地、炮塔、祭坛）的真实配置数据尚未从 C++ 侧迁移到 `SS_MapObjConfig.xml`；2) 超级兵提示广播使用的 `GSToGC.GameTips` protobuf 消息尚未编译。补齐这两项后，`loadMapConfigNpc()` 和 `broadcastGameTips()` 可以从占位 stubs 变为可投产代码。

## What Changes

- **填充 `SS_MapObjConfig.xml`**：从 C++ 侧地图数据迁移静态 NPC 配置（基地、炮塔、祭坛的 objTypeId、出生坐标、方向、阵营、可见范围），使 `MapObjConfigManager` 能加载真实数据
- **编译 `GSToGC.GameTips` proto 消息**：在 `.proto` 文件中添加 `GameTips` 消息定义（`campid` + `errocode`），重新编译生成 Java 类，使 `broadcastGameTips()` 从日志占位变为实际广播
- **补充集成测试**：验证 `loadMapConfigNpc()` 从 XML 创建静态 NPC、`broadcastGameTips()` 发送正确的 protobuf 消息

## Capabilities

### New Capabilities
- `battle-map-npc-data-migration`: 完成 C++ 静态 NPC 数据到 Java `SS_MapObjConfig.xml` 的迁移，以及 `GameTips` protobuf 消息的编译和集成

### Modified Capabilities
<!-- 无现有 spec 被修改 -->

## Impact

- **新增/修改文件**: `SS_MapObjConfig.xml`（填充真实数据），proto 文件（新增 `GameTips` message），`BattleNotifyService.java`（取消 proto 占位注释）
- **依赖**: 需要访问 C++ 侧的地图 NPC 配置源数据（SMapObjCfg）和 proto 定义文件
- **无 Breaking Changes**

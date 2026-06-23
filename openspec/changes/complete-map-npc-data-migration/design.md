## 设计

### 1. `SS_MapObjConfig.xml` 数据迁移

**C++ 源数据**位于 `CommonCPlus/Include/FBAll_Const.h` 的 `SMapObjCfg` 结构体：

```cpp
struct SMapObjCfg{
    UINT32   un32MapID;      // 地图 ID
    EObjectType eObjTypeID;  // 对象类型（unitTypeId）
    UINT32   un32ObjIdx;     // 对象索引
    INT32    n32CampID;      // 阵营
    CVector3D cBornPos;      // 出生坐标
    CVector3D cBorDir;       // 出生方向
    INT32    n32Visibility;  // 可见范围
    EAttackMode eAttackMode; // 攻击模式
};
```

**迁移策略**：
1. 从 C++ 配置/地图数据中提取每个 mapId 的 `SMapObjCfg` 列表
2. 按 `SS_MapObjConfig.xml` 的 schema 填充（已在 `MapObjConfigManager` 中定义）
3. 格式参考现有的 `SS_AltarConfig.xml` 等 XML：`<info MapID="1000">` 为容器，子元素为各字段
4. 支持的静态 NPC 类型：基地（building）、炮塔（turret）、祭坛（altar）

**示例数据格式**：
```xml
<info MapID="1000">
    <ObjIdx>101</ObjIdx>
    <ObjTypeId>20101</ObjTypeId>
    <CampId>1</CampId>
    <BornCoordinates>8334,6006,9182</BornCoordinates>
    <Orientation>1,0,0</Orientation>
    <Visibility>1000</Visibility>
    <AttackMode>0</AttackMode>
</info>
```

### 2. `GSToGC.GameTips` proto 编译

**现状**：`GSToGC.proto` 中已完整定义 `GameTips` 消息和 `eMsgToGCFromGS_NotifyGuideTips = 118` 枚举值，C++ 侧 proto 文件已复制到 `common/src/main/proto/GSToGC.proto`。

```proto
// GSToGC.proto 第 553-559 行（已存在）
message GameTips
{
    optional MsgID msgid = 1; // 协议ID: eMsgToGCFromGS_NotifyGuideTips 
    optional int32 errocode =2;
    optional int32 campid = 3;
}
```

**问题**：proto 定义已存在，但从未 `mvn compile` 重新生成 Java 类 `GSToGC.GameTips`，导致 `broadcastGameTips()` 处于占位状态。

**编译步骤**：
1. 运行 `mvn compile -pl common`（或全量编译）——无需修改任何 proto 文件
2. 确认生成 `GSToGC.GameTips` Java 类及 `GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips_VALUE` 常量
3. 更新 `BattleNotifyService.broadcastGameTips()` 取消占位注释

### 3. `BattleNotifyService.broadcastGameTips()` 启用

**当前代码**（占位）：
```java
public void broadcastGameTips(int tipsType) {
    // TODO: 待 proto 编译完成
    logger.info("[GAME_TIPS] broadcastGameTips called: tipsType={}", tipsType);
}
```

**目标代码**：
```java
public void broadcastGameTips(int tipsType) {
    GSToGC.GameTips msg = GSToGC.GameTips.newBuilder()
        .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips)
        .setCampid(0)
        .setErrocode(tipsType)
        .build();
    session.sendMsgToAllWatcher(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips_VALUE);
}
```

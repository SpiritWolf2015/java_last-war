# Proposal（对齐 C++ IfNotNeedSynSight，停止下发建筑 GOAppear）

## Why

用户实证推翻上一轮结论：**同一个 Unity exe 连 C++ 服务器能正常显示箭塔，连 Java 服务器才不显示**，
因此不是客户端资源包缺失，而是 Java 侧下发了 C++ 不会下发的消息。

只读源码实证（`cpp_lastwar` 只读）：

- `SSNPC.cpp:478-493` 的 `CSSNPC::OnAppearInSight` 有门禁
  `if (FALSE == IfNotNeedSynSight()) SendAppearMsg(cTempUserMap, m_cpsNPCCfg->eOT);`；
  `SSNPC.cpp:505-509` 定义
  `IfNotNeedSynSight() = IfNPC_Building() && eNPCCateChild != eNPCChild_Summon(20)
  && eNPCCateChild != eNPCChild_Summon_End(30)`，而 `SSNPC.h:50-54` 的
  `IfNPC_Building()` 即 `eNPCCate == eNPCCate_Building(3)`。
  ⇒ **建筑类 NPC 从不下发 GOAppear**；`OnDisappearInSight`（`SSNPC.cpp:495-503`）同样直接 return。
  C++ 仍对建筑调用 `SendHPMPMsg` / `SyncState` / `CheckGUnitNPCICO`，只是不创建客户端实体。
- 客户端建筑是**地图场景预置**：`conf/CSBattleMgr/MapObjCfg.xml` 每条带 `ReplaceID`
  （`JLTPS001` 箭塔 A、`WLTPS001` 箭塔 B、`JLBYPS001`/`WLBYPS001` 祭坛等），
  与 `un32ObjIdx` 一一对应，服务端只需按 `objguid` 同步状态，不需要发 GOAppear。
- Java 侧 `SightNotifyService.sendUnitsAppear*` 对 `validUnits` 全量 `addInfo`，
  把 14 个静态建筑的 `obj_type_id=21004/21005/21008/21009/...` 下发。
  `[SIGHT_APPEAR]` 日志实证 `watcher=1, objguid=7, objTypeId=21009, camp=2`、
  `objguid=1, objTypeId=21006` 等，gate `Forwarded message 12` 本局 99 次。
- `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml` 实证这 14 个 type 的
  `eNpcType` 全为 3（Building），`eNpcChildType` 为 0/10/11/12/13，均非 20/30
  ⇒ C++ 门禁对它们**全部命中**。
- 客户端 `OnNetMsg_NotifyGameObjectAppearCoroutine`（`CGLCtrl_GameLogic_MsgHandler.cs:3151-3156`）
  按 `obj_type_id` 走 `NpcManager.CreateEntityModel` → `EntityManager.CreateEntityModel` 拼
  `Monsters/` + `NpcName`；`21005→Jianta_B`、`21009→Altar_B` 触发
  `can not find the resourceMonsters/Jianta_B` / `Altar_B` 与 `Handle Error msgid: 12`
  （用户提供的客户端 `output_log.txt` 各 2/4 次）。

## What Changes

- `UnitCfgConsts` 增 `NPC_CATE_CHILD_SUMMON` / `NPC_CATE_CHILD_SUMMON_END`；
  `NpcUtils` 增 `isNotNeedSynSight(NPC)`，对齐 C++ `CSSNPC::IfNotNeedSynSight`。
- `SightNotifyService` 的 GOAppear 组包与 DisappearInfo 组包跳过被抑制单位，
  **保留** HPMP / State / AltarIcon / HeroInfo 等快照下发（对齐 C++ `OnAppearInSight` 其余调用）。
- 新增定向测试与真红验证；运行实证 `[SIGHT_APPEAR]` SHALL 不再出现 14 个建筑 type。
- 订正上一轮主 spec `battle-static-and-economy-sync` 的 D4 错误定性，并在 ss 知识库追加订正段落。

## Capabilities

### New Capabilities
- `battle-building-sight-sync`：建筑类 NPC 的视野同步抑制契约（对齐 C++ `IfNotNeedSynSight`）。

### Modified Capabilities
- `battle-static-and-economy-sync`：D4「静态建筑实例化责任边界」订正为 Java 侧错误下发
  GOAppear，而非客户端资源包缺失。

## Impact

- `scene-server`：`UnitCfgConsts` / `NpcUtils` / `SightNotifyService` + 新增测试；
  不改协议、不改线程模型、不改 Unity/C++ 只读源、不改 `BattleSession`。

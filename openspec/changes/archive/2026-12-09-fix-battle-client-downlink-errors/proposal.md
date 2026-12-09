# Proposal（联调报错收口：视野下行消息与断连链路）

## Why

用户实测一局战斗（2026-12-09 18:59~19:03）后提供 Java 服务器日志与 Unity `output_log.txt`：
客户端进战斗场景出现 105 个 `NullReferenceException`（89 个 `VirtualStickUI.cs:130`、
16 个 `BuffManager.cs:157`）、17 个 `EffectManager::AddEffect` "already exsited" LogError；
gate-server 在客户端退出后打印 201 条 `Client 1023 not found or disconnected`；
scene-server 另有 6 条 WARN（5 条 AI `gameClientNetId=0`、1 条进战竞态）。

只读取证（`cpp_lastwar` / `unity_lastwar` 只读，均未写入）：
- C++ `SSkillEffect_Buf.cpp:290/:312`（`set_effectid`，实测行号）只有 `CSSSkillEffect_Buf` 的
  `OnAppearInSight` / `OnDisappearInSight` 下发 `GSToGC::BuffEffect`，
  `effectid` 取 `m_pCfg->un32SkillModelID`（即 `SkillCfg_buff.xml` 的 `un32ID`）。
  客户端 `BuffManager.AddBuff` 把 `pMsg.effectid` 当 `buffTypeID`，
  `ConfigReader.GetBuffInfo` 从 `Config/SkillCfg_buff` 取 `BuffConfigInfo`；
  `RemoveBuff(BuffManager.cs:157)` 访问 `bi.eFlyEffectID` 时未对 `bi` 判空。
- Java 侧 `applyEffectCateToConfig` 把 `SkillModelAccountCfg` 等非 Buf 模型也落到
  `EffectType.BUFF`，其 `skillModelID` 不在客户端 Buff 表里。
- `gate-server.log` 中 `msgId=72`(RangeEffect) 转发 34 次、`73`(RangeEffectEnd) 32 次，
  客户端 17 个 "already exsited" 恰为 17 个 range 各重复下发一次。
- C++ `CGSKernel::OnUserLost(GSKernel_MainThread.cpp:274-289)` 断连会上报离线；
  Java 侧 `GSUserOfflineHandler` 与 `GSUserOfflineDeserializer` 已就绪，但 gate 侧无发送方。
- 客户端 `VirtualStickUI.cs:130` 在 `PlayerManager.Instance.LocalPlayer` 为 null 时未判空，
  本地玩家只在收到 `NotifyGameObjectAppear` 后建立；本局 GOAppear 于 18:59:48 下发。

## What Changes

- `SightSystem.addSightObject` 与 `bindChildSightObject` / `seedRangeToCurrentWatchers`
  共用 `playerVisibleObjGuids` 判重，消除同一 `RangeEffect.uniqueid` 的双路径重复下发。
- `EffectConfig` 增 `skillModelBufCfg` 标记，`buildBuffMsg` 只对 Buf 模型下发
  `BuffEffect`，对齐 C++ `CSSSkillEffect_Buf` 的下行边界。
- `GateNettyServer.onConnectionInactive` 发送既有 `GSToSS.UserOffLine(16388)`，
  由 SS 侧清 netinfo 并标记战斗内离线，止住退出后持续广播。
- `BattleMessageService` 只在 `gsid/gcnid > 0` 时登记 netinfo；
  `ReportGCMsgHandler` 把进战竞态的 WARN 改为带重试语义的 INFO。
- C1（89 个摇杆 NRE）排查结论：客户端固有缺陷，Unity 只读不可改；
  bootstrap 静默期无稳定可修延迟，SHALL NOT 为压缩空窗偏离 C++ 一次性入场语义。

## Capabilities

### New Capabilities
- `battle-downlink-contract`：视野下行消息唯一性、BuffEffect 配置边界与断连清理契约。

### Modified Capabilities
（无）

## Impact

- `scene-server` / `gate-server` 源码与定向测试；不改协议、不改线程模型、
  不改 C++ / Unity 只读源、不改 `BattleSession`。
- 触及 A1（线程边界不变）、A6（完整复刻 C++ 语义）、A10（一文件一主体 /
  P1 结构变更 / 四层卫生）；逐条核对见 design.md。
- 用户需重启 Java 服务后再测一局验证日志收敛；`git push` 仍由用户手动执行。

## 1. 建立回归基线

- [x] 1.1 `mvn -pl scene-server "-Dtest=ReportGCMsgHandlerRoutingTest" test` → 10/10 通过（删除前基线）

## 2. 确认删除安全性

- [x] 2.1 全量扫描 scene-server 中 `getMessageId()` 返回 `GCToSS.MsgNum.*` 的 handler——实际有 **5 个**，多于 tasks 原估计：
  - `AskPingSSHandler`(16385)：与 `GSToSS.AskPing` 冲突（由 change `gs-reply-gc-ping-locally` 移交）
  - `AskEnterBattleHandler`(16386)：与 `GSToSS.AskRegiste` 同值，但已被 `GateServerHandler` 覆盖（启动日志证实 16386 上是 `GateServerHandler`），不占位
  - `AskMoveDirHandler`(16387)：与 `GSToSS.ReportGCMsg` 冲突，抢占 `SceneReportGCMsgHandler` ★本次主因
  - `AskTrySelectHeroHandler`(16505) / `AskSelectHeroHandler`(16506)：`GSToSS` 数值段止于 16400，无冲突、不占位
- [x] 2.2 确认 `ReportGCMsgHandler.handleMoveDir` 存在（定义 `:315`，switch 于 `:109` 分发）且能完成移动投递
- [x] 2.3 grep 确认 `AskMoveDirHandler` 与 scene 侧 `AskPingSSHandler` 在 main/test 中均无外部引用
- [x] 2.4 确认 `VirtualThreadBattleMessageHandler` / `EnhancedBattleSessionManager` 仍被 `BattleEntryAppService` / `BattleSession` / `BattleProcessorInitializer` 等使用，删除不产生 bean 失效

## 3. 删除直连残留

- [x] 3.1 删除 `scene-server/.../handler/AskMoveDirHandler.java`
- [x] 3.2 核对 `SceneServerDeserializerConfig`：msgId 16385 的注册项已处于 `/* ... */` 注释块内，运行时不存在，无需改动
- [x] 3.3 删除 `scene-server/.../handler/AskPingSSHandler.java`（由 change `gs-reply-gc-ping-locally` 移交）
- [x] 3.4 确认删除后 SceneServer 侧 16385 无注册者；`GSToSS.AskPing`(16385) 当前无发送方（GateServer 未发该心跳），行为不受影响

## 4. 固化防回归断言

- [x] 4.1 新增独立测试类 `SceneServerHandlerRegistryTest`，含两条断言：
  - 从 `MessageHandlerManager` 按 16387 取 handler，`getName()` SHALL 等于 `SceneReportGCMsgHandler`
  - `Class.forName` 断言 `AskMoveDirHandler` / `AskPingSSHandler` 均已不存在
  - **实现偏差**：原计划加在 `ReportGCMsgHandlerRoutingTest`，因该类用 `@ExtendWith(MockitoExtension.class)` 严格 stub，`@BeforeEach` 的 stub 在新测试中未使用会抛 `UnnecessaryStubbingException`，故改为独立测试类（无 Mockito 依赖）
- [x] 4.2 现有 `shouldForwardAskMoveDir` 已覆盖「投递 `othermsgid=16387` 的 `GSToSS.ReportGCMsg` → 路由到 `ReportGCMsgHandler` 且无类型错误日志」

## 5. 验证

- [x] 5.1 `mvn -pl scene-server "-Dtest=ReportGCMsgHandlerRoutingTest,BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest,SceneServerHandlerRegistryTest" test` → 24/24 通过
- [x] 5.2 重启后检查启动日志（2026-10-18 已通过）：`(ID: 16387) in server: SceneServer` 只出现一次（此前为 `SceneReportGCMsgHandler` 与 `AskMoveDirHandler` 各一次）
- [~] 5.3 客户端实连验证——**部分达成，剩余部分受阻于 change `send-notify-match-team-info`**：
  - ✅ 达成：ping 不再掉线（`gs-reply-gc-ping-locally` 的效果），客户端稳定停留在大厅
  - ❌ 未达成：点人机对战无 UI 反应，未走到进战斗，因此 `scene` 日志未出现 `[BATTLE_FLOW] ReportGCMsg received`
  - 根因定位：客户端发 8280 创建队伍后，CentralServer 成功创建但**未下发 `NotifyMatchTeamBaseInfo`(222) / `NotifyMatchTeamPlayerInfo`(223)**，客户端停在原地也不再发 8284。属 CentralServer 匹配通知缺失，已另开 change `send-notify-match-team-info` 承载，不在本 change 范围
  - 旁证：本 change 的直接目标已达成——`Unexpected message type for AskMoveDir` 已彻底消失
- [x] 5.4 记录 `ReportGCMsgHandler` 恢复收包后新暴露的缺陷：本次实连中 **未观察到新缺陷**（因客户端未走到进战斗，16386/16505/16506 等分支尚未被触发）。后续 `send-notify-match-team-info` 打通进战斗链路后需重新执行本项

## 6. 收尾

- [ ] 6.1 变更归档（`/opsx:archive`），把 `scene-server-gate-forward-routing` 合入 `openspec/specs/`

## 遗留发现（未处理，待确认）

scan 出的 GC 直连 handler 还剩 3 个，本次**未删除**：

- `AskEnterBattleHandler`(16386)：已被 `GateServerHandler` 覆盖，永不执行，无害
- `AskTrySelectHeroHandler`(16505) / `AskSelectHeroHandler`(16506)：不与 `GSToSS` 冲突，但也永收不到包（SceneServer 只收 `ReportGCMsg` 16387），属死代码

spec `scene-server-gate-forward-routing` 的要求是「任何 handler 的 `getMessageId()` SHALL NOT 返回来源于 `GCToSS.MsgNum` 的值」，严格讲这 3 个也该清理。但它们不抢占任何位置、不造成故障，删除前需逐个确认 `ReportGCMsgHandler` 的 16386 / 16505 / 16506 分支已完整覆盖其业务实现，故留待确认后再动。

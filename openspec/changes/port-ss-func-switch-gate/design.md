# 出生门控：把 C++ SSFuncSwitch 与 m_bIsCanRushNpc 移植到 Java

## 1. C++ 原件

- `CSSBattle::OnAllNPCFunc`（`SSBattle.cpp:571-587`）：三路独立 if，无 else、无短路
- `m_bIsCanRushNpc`（`SSBattle.cpp:537-551`）：时间判据（不是玩家数），gate 住 `OnAllNPCFunc` 整个调用
- `SSFuncSwitch`（`SSCfgMgr.h:36-57`）：6 个字段，构造 `clear()` 全 0，靠 CS 16426 打开
- 来源链：`CSGlobalCfg.cfg` → `CSBattleMgr.cpp:561-573` → `CSToSS.SSGameFuncSwitch`(16426) → `SSCfgMgr.cpp:1347-1361`
- GM 热改：`SSBattleMgr_CSGMMsg.cpp:70-84`，入口本身被 `gmSwitch` gate（`:35`）
- 调用频率：`OnHeartBeat` 的 Playing 分支每帧（`SSBattle.cpp:548-551`）

## 2. 决策 1：开关做成 `@Component` manager，而不是留在 handler 字段上

进程级单例语义应按 `.codebuddy/rules/禁止手写进程级单例.md` 交给容器；handler 是无状态消费方，
按薄转发处理（与 `BattleFinishRulesService` 同款）。默认全 0 与 C++ `clear()` 一致。

## 3. 决策 2：不改 BattleSpawnSystem 的 tick 编排，只在 stage 外圈加 gate

`runTickStage` 负责耗时埋点与异常兜底，保留；gate 放在 lambda 之前（短路即不进入 stage），
与 C++ 三路独立 if 等价（某一路关闭不影响其它两路的埋点）。

## 4. 决策 3：CS 发送端必须同批修

`CsCfgFanoutService#sendGameLogSwitch`（:229-234）现在只 setMsgid，其余字段全空。
只改 SS 侧 = 线上出兵全关。因此本 change 把 CS 侧列为必做任务而非后续项。
Java 没有 `CSGlobalCfg.cfg` 这一配置源，用新增配置属性（默认 1）替代，值对齐线上取值。

## 5. 决策 4：总闸与首兵延迟同批接线（可分离）

`battleRushNpcUnlocked` / `battleRushNpcTimeMillis` 已存在但只服务时间同步消息，
`setBattleRushDelayMillis` 零调用方。本 change 顺手接线，否则三路 gate 生效后
「开局立刻出兵、没有 C++ 的首兵延迟」这个偏差仍然存在。
`eDelay_Solder` 的 Java 等价源是已加载的 `CSBattleMgr/MapConfig/SS_DelayConfig.xml`。

## 6. 【待确认】

Java 是否有独立于引导战的兵线小兵系统（`SSSolderSev` 对应物）。
`BattleMapNpcManager.java:31` / `:519-527` 把 `OnBornNPCFunc` 映射为 `processGuideBornSoldier`，
若确实缺失，则 `solderSwitch` 暂时只 gate 引导出兵，兵线系统补齐时再挂上。

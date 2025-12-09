# Robot 客户端协议迁移规划

## 现状概述
- `robot-client` 已引入 Stateless4j 状态机，但仅覆盖 `LOGIN_SERVER → BALANCE_SERVER → GATE_SERVER` 三个粗粒度阶段。
- 目前可自动处理的协议消息仅有：
  - LoginServer → Robot：`eMsgToGCFromLS_NotifyLoginResult (512)`、`eMsgToGCFromLS_NotifyServerBSAddr (513)`
  - BalanceServer → Robot：`eMsgToGCFromBS_AskGateAddressRet (203)`、`eMsgToGCFromBS_OneClinetLoginCheckRet (204)`
  - GateServer → Robot：`eMsgToGCFromGS_GCAskPingRet (1)`、`eMsgToGCFromGS_NotifyUserGameInfo (46)` 等少量登录成功通知
- 战斗/匹配/场景相关协议尚未接入，状态机无法进入文档中描述的 `RBS_*` 与 `eSSBS_*` 子状态。

## 协议分层与目标
参考 `docs/network/ROBOT_NETWORK_PROTOCOL_ANALYSIS.md`，需要覆盖三类流程：
1. **登录流程**：完成 `RLS_None → RLS_GsHadGetBaseInfo`。
2. **战斗（匹配/房间）流程**：完成 `RBS_None → RBS_InBattleNow`。
3. **战斗场景流程**：完成 `eSSBS_SelectHero → eSSBS_Finished`。

## 待移植协议与对应服务器
| 流程阶段 | Robot 端需新增的协议 handler/请求 | 需要响应的服务器模块 |
| --- | --- | --- |
| 登录收尾（Gate 阶段） | `NotifyHeroList (7)`, `NotifyBattleBaseInfo (8)`, `NotifyBattleSeatPosInfo (9)`, `NotifyUserGameInfo (46)` | `gate-server`（向机器人推送战斗准备数据） |
| 匹配/房间/战斗状态 | 接收：`NotifyBattleStateChange (10)`, `NotifyCurBattleChange (11)`, `NotifyBattleHeroInfo (21)`, `NotifyBattleAllUserInfo (92)` 等；发送：`AskCreateMatchTeam`, `AskStartMatch`, `AskRoomList`, `AskAddRoom`, `AskReadyRoom`, `AskStartRoom`, `AskGMCmd` | 请求由 `gate-server` 处理；若涉及匹配分配需 `balance-server` / `central-server` 协同 |
| 战斗场景（SceneServer） | 接收：`NotifyGameObjectAppear/Disappear (12/13)`, `NotifyGameObjectFree/Run/Prepare/Release/Dead (14-19)`, `NotifyHP/MPChange (26/27)`, `NotifyTryToChooseHero (28)`, `NotifySkillInfo (39)`, `NotifyBattleFinish (40)` 等；发送：`AskSelectHero`, `AskLoadMapComplete`, `AskUseSkill`, `AskMoveTo`, `AskAbsorb`, `AskAlwaysAutoAtk` 等 | `scene-server`：广播 `GSToGC` 消息、处理 `GCToSS` 指令；若 Gate 充当转发需同步实现中继逻辑 |

## 建议的实施顺序
1. **Gate 登录收尾**：先补齐战斗基础信息通知，保证登录流程全链路（`RLS_GsHadGetBaseInfo`）可达。
2. **匹配/房间/战斗状态**：建立房间/匹配流程所需的请求与通知，驱动 `RBS_*` 状态切换。
3. **战斗场景**：实现 SceneServer 的实时同步与指令通路，支持 `eSSBS_*` 状态及 AI 行为。
4. **扩展状态机**：随着协议接入，将 `RobotStateMachine` 拓展为登录/战斗/场景三级层次，并让 `RobotClientManager` 根据状态触发相应 AI。

## 支撑工作
- `common` 模块中的 `GCToCS.proto`、`GCToSS.proto`、`GSToGC.proto` 已定义全部消息；重新运行 `protobuf-maven-plugin` 即可生成 Java 类。
- 每次引入新的协议，都需同步编写对应服务器 handler 并更新 `robot-client` 状态机映射，确保消息闭环。


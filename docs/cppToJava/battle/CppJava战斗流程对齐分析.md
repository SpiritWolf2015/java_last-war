# C++ vs Java 战斗流程对齐分析

## 关键协议与消息
- CS→SS `CSToSS.proto`:
  - CreateBattle = 16500, CreateBattleResponse = 8300
- GC→SS `GCToSS.proto`:
  - AskEnterBattle = 16386
  - AskTrySelectHero = 16505
  - AskSelectHero = 16506
  - ReportLoadBattleComplete = 16520
- SS→GC `GSToGC.proto`:
  - BattleStateChange = 10
  - HeroList = 7
  - TryToChooseHero = 28
  - BattleHeroInfo = 21

## C++ 端核心流程（摘要）
1. CS 组装 CreateBattle（带 seat/grpID/可用英雄/符文/AI…）→ PostMsgToSS；玩家状态 Wait→Async。
2. SS 收 CreateBattle：建战斗、落地玩家/AI数据、回 CreateBattleResponse、推 BattleBaseInfo，初始状态 SelectHero。
3. EnterBattle：回 HeroList(timeDiff)、BattleStateChange(statetimeleft)，补发当前 TryToChooseHero/HeroInfo；重连分支。
4. 选人阶段：TrySelectHero 广播 TryToChooseHero；SelectHero 广播 HeroInfo；60s 超时或全选完→SelectRune。
5. 符文阶段：10s 后→Loading。
6. Loading：全员 ReportLoadBattleComplete 或超时→创建英雄、同步 HeroInfo/视野→Playing。
7. Playing：心跳、掉线 30s 转 AI；Finish 报 CS 结算。

## Java 现状与缺口
- 状态机缺失：Battle 初始仍 WAITING，无 SelectHero/SelectRune/Loading→Playing 的超时推进；statetimeleft 粗糙。
- EnterBattle：仅回 HeroList+BattleStateChange，无补发当前 TryToChooseHero/HeroInfo；无重连分支。
- 选人逻辑：VirtualThread 路径未调用 BattleService 校验/落地/广播；未校验状态、同队重复、可用英雄列表。
- TrySelectHero/SelectHero 广播与持久化割裂；pos/seat 固定 0。
- LoadComplete：未汇聚全员/超时后统一切 Playing，未创建英雄/同步。
- CreateBattle 数据对齐不足：未携带可用英雄、符文页、AI 等；Battle 初始状态未置 SELECTING_HERO。
- 掉线/AI：未实现 30s 转 AI 与重连恢复。
- statetimeleft 估算不符 C++ 阶段时长；重连补发缺失。

## 建议的优先修复清单
1) 建立状态机与定时推进：SelectHero(60s)→SelectRune(10s)→Loading(全员/超时)→Playing，并广播 BattleStateChange(statetimeleft)。  
2) EnterBattle 补发当前选人进度（TryToChooseHero/HeroInfo），区分重连，失败返回 AskRet。  
3) 统一选人处理：VirtualThread/ReportGCMsg 都调用 BattleService 校验并广播（用 seat/position）。  
4) LoadComplete 汇聚：全员完成或超时后统一切 Playing，创建英雄/同步 HeroInfo。  
5) CreateBattle 对齐 C++：携带可用英雄、符文页、AI，初始状态设 SELECTING_HERO。  
6) 掉线/AI 及重连恢复：Playing 阶段离线计时→AI，占位不踢；重连清除 AI、补发状态。  
7) 修正 statetimeleft 计算与状态值映射，广播使用正确 msgId 与 pos。  

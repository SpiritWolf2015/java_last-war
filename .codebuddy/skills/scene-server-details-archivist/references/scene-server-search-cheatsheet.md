# SceneServer 检索速查表

> **适用范围**：本手册 / 速查表是 `ss`（SceneServer）专用实例。其它服务器按
> `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md` 的 token→目录映射定位知识库，
> 检索用 `.codebuddy/scripts/search_cpp_server.py --server <token>`，
> 收尾规则见 `.codebuddy/rules/移植文档沉淀规则.md`。

## 1. 核心目录

- `SceneServer/SSBattleMgr/`：C++ 场景服战斗主逻辑核心目录。
- `java_last-war/docs/cppToJava/servers/scene/`：总览与迁移对照文档。
- `java_last-war/docs/cppToJava/servers/scene/details/`：模块级深挖沉淀文档。

## 2. 模块 → 文件前缀 → 高频搜索词

| 模块 | 主要文件前缀 | 高频搜索词 | 典型问题 |
|---|---|---|---|
| `thread` | `SSWorkThreadMgr`、`SSBattleMgr` | `OnMsgFromGC_`、`BattleLogicThreadActor`、`HeartBeat`、`m_asGCMsgHandler` | 消息怎么进 battle？谁在跑 tick？ |
| `battle` | `SSBattle` | `DoPlayHeartBeat`、`Ask*`、`ResetPos`、`sendAppear`、`UserAskReconnect` | Battle 自己负责什么？生命周期和门面在哪？ |
| `damage` | `SSGameUnit`、`SSSkillEffect_Caculate` | `ApplyHurt`、`ChangeFPData`、`AddKill`、`CalculateAssit` | 扣血、护甲、击杀/助攻怎么收口？ |
| `move` | `SSMove`、`SSAStar`、`SSSkillEffect_Move`、`SSAI` | `AskStartMoveToTar`、`TestNextStepMove`、`TryTurnDir`、`ResetPos`、`GetLastFreePosByPath` | 为什么能走？为什么会停？为什么不会穿模？ |
| `skill` | `SSSkill`、`SSEffectMgr`、`SSSkillEffect_` | `Start`、`HeartBeat`、`End`、`AddEffectsFromCfg`、`StopDependedEffect` | 技能状态机怎么跑？效果怎么挂接？ |
| `passive` | `SSPassive`、`SSPassitive`、`SSSkillEffect_Buf` | `TriggerPassive`、`OnAdd`、`OnRemove`、`PassitiveSkillLoad` | 被动怎么挂、怎么触发、怎么同步？ |
| `ai` | `SSAI`、`SSAI_Hero`、`SSBTree` | `SelectTarget`、`AskMoveTar`、`PrepareSkill`、`modelId` | AI 什么时候切目标、追击、放技能？ |
| `sight` | `SSight`、`SSBattle` | `CheckObjectInSight`、`AddWatcher`、`OnAppearInSight`、`Disappear` | AOI 怎么补发？ChildSight 怎么跟？ |

## 3. 推荐搜索姿势

### 3.1 先按模块聚焦

```bash
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py AskStartMoveToTar --module move
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py UserAskReconnect --module battle --include-docs
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py "TriggerPassive|PassitiveSkillLoad" --module passive --regex
```

### 3.2 再从入口扩到主链

常见扩展顺序：

1. 入口协议 / `Ask*`
2. `Battle` 门面
3. `Mgr` / `System` / `Effect` 执行器
4. `Stop/Reset/Remove/Disappear` 收尾边界

### 3.3 最后补设计原因

补搜以下词，常能找到关键边界或工程折衷：

- `If*`
- `Check*`
- `Reset*`
- `Try*`
- `Stop*`
- `Remove*`
- `Cache`
- `Time`
- `Interval`

## 4. 当前 `details` 已覆盖主题（截至 2026-04-02）

- `02.2.1-Battle主循环-生命周期与重连恢复.md`
- `02.2.2-Battle主循环-重连世界快照与AOI恢复细节.md`
- `03.1.1-伤害结算-公式层与最终扣血链.md`
- `03.1.2-伤害结算-击杀与助攻归因链.md`
- `04.1.1-移动系统-AStar寻路与位移执行链.md`
- `04.2.2-移动系统-ForceMove边界与ResetPos.md`
- `05.2.1-技能效果系统-状态机与效果链.md`
- `05.4.2-被动技能-ChildSight与视野补发.md`
- `06.3.1-AI-执行器与机器人行为树.md`
- `07.3.1-视野系统-AOI与Watcher补发机制.md`

## 5. 下一批高价值候选选题

### 5.1 线程 / 消息模型

- `01-消息线程-Handler表与Battle分发链.md`
- `01-消息线程-BattleLogicThreadActor与固定步长心跳.md`

### 5.2 Battle 生命周期

- `02-Battle主循环-停止清理与对象移除顺序.md`
- `02-Battle主循环-玩家离场与成员影子表收口.md`

### 5.3 单位 / 伤害 / 被动

- `03-单位系统-FPData属性修改与恢复链.md`
- `05-被动技能-触发类型矩阵与冷却门禁.md`

### 5.4 技能 / 效果

- `05-技能效果系统-Buff替换叠层与驱散规则.md`
- `05-技能效果系统-Range Fly Leading Link 长尾边界矩阵.md`

### 5.5 AI / 视野

- `06-AI-仇恨选择与切目标主链.md`
- `06-AI-NPC Soldier Wild Building 分型策略.md`
- `07-视野系统-隐身反隐与owner-sight规则.md`

## 6. 新建文档骨架

需要快速起稿时，运行：

```bash
python .codebuddy/skills/scene-server-details-archivist/scripts/create_detail_doc.py 06-AI-仇恨选择与切目标主链.md
python .codebuddy/skills/scene-server-details-archivist/scripts/create_detail_doc.py 01-登录令牌-签发链路.md --server ls
```

脚本默认在 `SceneServerAnalysis/details/` 下生成标准结构；带 `--server <token>` 时按 `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md` 的映射落到对应服 `details/`，便于后续只补内容不重搭框架。

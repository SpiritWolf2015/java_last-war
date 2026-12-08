# 02-Battle主循环-AI座位英雄类型回写与重连一致性

> 沉淀时间：2026-11-26。关联 openspec change `fix-ai-seat-heroid-reconnect`（**已实施、活动待归档**，tasks 全部勾选）。
> 所有 C++ / Java / proto 行号均 `grep -n` 与 ss 专用检索脚本实测（SCANNED FILES 非空，排除 `CommonCPlus/` 与 `ThirdFunc/`）。
> C++ 外部源码绝对路径根：`C:/lastWar/Server_2015021/cpp_lastwar/`（只读原件，GBK+CRLF）。
> proto 契约：`common/src/main/proto/GSToGC.proto:1682-1688`（`ReconnectInfo{ heroid=4; ifselected=5; }`）。
>
> **「只增不改」留档说明**：本文及本轮同步的 `details/00-索引与写作约定.md`、`08-Java迁移代码对照表.md`、
> `02-C++战斗状态机与Battle生命周期.md` 一律遵守 `.codebuddy/rules/移植文档沉淀规则.md` 规则 1 —— 对既有文档
> **只追加、不覆盖、不重编号**，历史结论原文全部保留。change 仍为活动状态；归档（`mv` 到 archive）、
> delta spec 同步主 spec 由主 agent 单点执行，doc-syncer 不做、不改 Java 代码、不 commit。

---

## 1. 背景与范围

**要回答的问题**：AI 座位（未主动选英雄的真人 / 机器人座位）在**断线重连**时，为什么下发的
`NotifyReconnectInfo.ReconnectInfo.heroid` 恒为 0、`ifselected` 恒为 false，与同一单位出场时
`GOAppear.AppearInfo.obj_type_id` 的真实 heroTypeId 不一致？根因在哪一侧、修复该改数据还是改读取？

起因是代码评审（`change-review` WF-3 试点，`battle-hero-variety`）发现并已由对抗验证确认：
Java 侧重连消息的 `heroid` 完全取自 `BattleUserInfo.characterTypeId`，而该字段**此前只在玩家主动选英雄
路径被回写**（`BattleService.java:253` / `:306` 的 `setCharacterTypeId`）。`battle-hero-variety` 引入的
bootstrap 自动分配（`BattleHeroTypeAssigner`）算出 heroTypeId 后**只用于出场**（`GOAppear` 的
`setObjTypeId`），没有回写 `BattleUserInfo.characterTypeId`，导致读取侧拿到空值。

**本文覆盖**：

- C++ 侧「出场与重连共用同一座位字段」的完整证据链与行号（含 `ifselected` 的对抗验证）
- Java 侧「回写数据侧而非读取侧」的修复落点、门禁条件与连带影响
- 4 个定向测试覆盖的 5 个 spec Scenario，以及真机联调未闭环的【待确认】

**本文不覆盖**：

- `BattleHeroTypeAssigner` 的分配算法与地图默认英雄配置（见 `02-Battle主循环-地图默认英雄按mapId配置.md`）
- 重连门禁分层与世界快照恢复顺序（见 `01-消息与线程模型-EnterBattle、Offline、Reconnect门禁与世界恢复边界.md`、
  `02-Battle主循环-生命周期与重连恢复.md`、`02-Battle主循环-重连世界快照与AOI恢复细节.md`）
- `GOAppear` 的 objGuid / masterguid / 出生点口径（见 `02-Battle主循环-静态建筑创建与祭坛兵刷新链.md`、
  `02-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`）

---

## 2. 结论摘要

1. **C++ 的 `m_asBattleUserInfo[i].un32HeroTypeID` 是出场（`GOAppear.obj_type_id`）与重连
   （`NotifyReconnectInfo.heroid`）共用的同一座位字段**：`SSBattle_MsgPoster.cpp:235`
   `pReconnectInfo->set_heroid(m_asBattleUserInfo[i].un32HeroTypeID)`；hero panel 同源佐证
   `SSBattle_AskHandler.cpp:339` `heroinfo->set_heroid(Info->un32HeroTypeID)`。Java 侧曾因
   `BattleHeroTypeAssigner` 只把分配结果用于出场、未回写 `BattleUserInfo.characterTypeId`，
   导致 AI 座位断线重连时 `heroid` 恒 0、`ifselected` 恒 false。
2. **修复方式是回写数据侧（bootstrap 内），不改 `BattleReconnectAssembler` 读取侧**：后者读
   `characterTypeId` 是对的，与 C++ 读 `un32HeroTypeID` 同源同理；问题在数据没写回，改读取侧会造成两处语义分叉。
3. **`ifselected` 已对抗验证**：C++ 取 `bIfHeroChoosed`（`SSBattle_MsgPoster.cpp:236`），AI 座位在
   `SSBattle.cpp:232`（到选英雄时间随机挑选）/ `:278`（超时强制指派）均置 TRUE；Java 侧判定
   `BattleUserInfoUtils.getHeroChoosed(info) || (IN_PROGRESS && characterTypeId > 0)`，回写后自然为 true，
   与 C++ 一致。**SHALL NOT 额外 `setHeroChoosed(true)`**：其余 4 个读取点均在 SELECTING_HERO 阶段 / 日志，
   bootstrap 在 IN_PROGRESS 之后执行，回写 `characterTypeId` 不会误触。
4. **两处连带修正**：结算路径 `BattleService.java:779-781` 在回写后由退化的 `characterId` 变为真实
   heroTypeId（与 `GOAppear.obj_type_id` 同源）；`BattleReconnectAssembler.java:39-44` 的 `buildHeroList`
   回退分支（无 `canUseHeroList` 时遍历座位）也会读到 AI 座位新值，从 0 变为真实 heroTypeId。
   两者都是同源修正、不改变协议形态，符合预期。
5. **【待确认】本轮未跑 Unity 真机联调（AI 座位断线重连）**，以 4 个定向测试 + 全量回归替代；
   真机复验留待人工。按规则 5 显式留档，SHALL NOT 写成「联调已通过 / 已验证」。详见第 10 节。

---

## 3. 关键类与职责

### C++ 侧（只读原件）

| 类 / 结构 | 职责 | 关键字段 |
| --- | --- | --- |
| `SBattleUserInfo`（`SSBattle.h:74/94`） | 每个座位一份，`m_asBattleUserInfo[]` 数组元素 | `un32HeroTypeID`（出场/重连共用的英雄类型）、`bIfHeroChoosed`（是否已定英雄）、`bIfOB` |
| `CSSBattle`（`SSBattle.cpp`） | 战斗状态机；选人阶段给 AI 座位挑英雄并置 `bIfHeroChoosed = TRUE` | `CheckSelectHeroTimeout`（`:226-283`） |
| `SSBattle_MsgPoster.cpp` | 组包对外消息；`PostMsgToGC_NotifyReconnectInfo` 里逐座位下发 heroid/ifselected | `:235` / `:236` |
| `SSBattle_AskHandler.cpp` | 请求入口；hero panel 组包同源读 `un32HeroTypeID` | `:339` |

构造初值：`SSBattle.h:94` `un32HeroTypeID(0), bIfHeroChoosed(FALSE), ...` —— 0 是「无英雄」哨兵，
FALSE 是「未定英雄」，二者都由选人阶段推进改写，**不是死字段**（全库多处读写点）。

### Java 侧

| 类 / 方法 | 职责 |
| --- | --- |
| `BattleHeroTypeAssigner.assign(seed, users, mapId)` | **纯分配**：返回 `int[]`，不碰 `BattleUserInfo`（design 决策 1），可单测、无副作用 |
| `BattleService.bootstrapBattleWorldIfNeeded(...)`（`:884`） | bootstrap 世界装配主链；在 `assign` 之后、GOAppear 之前回写分配结果 |
| `BattleService.applyAssignedHeroTypeIds(...)`（`:951` 调用，`:1164-1180` 方法体） | **本轮新增**：把分配结果写回座位 `characterTypeId` |
| `BattleUserInfo.characterTypeId` | 出场 `GOAppear.obj_type_id` 与重连 `heroid` 共用的数据侧字段 |
| `BattleReconnectAssembler.buildReconnectInfo(...)`（`:61-94`） | 读取侧；`:79-82` 算 `heroSelected`、`:87` `setHeroid` |
| `BattleUserInfoUtils.getHeroChoosed(info)`（`:72`） | 「已选英雄标记」静态工具方法（design/tasks 简写为 `getHeroChoosed(info)`） |

---

## 4. 核心函数与调用链

**C++ 主链（同源字段怎么被两处消费）**：

```
CSSBattle::CheckSelectHeroTimeout (SSBattle.cpp:226-283)
  ├─ :226  if (bIfHeroChoosed == FALSE && ...)
  ├─ :232      AI 到选英雄时间随机挑选 → bIfHeroChoosed = TRUE
  └─ :269-278  超时强制指派 RandomPickHero → bIfHeroChoosed = TRUE   （随后进选符文）
        │
        ▼  m_asBattleUserInfo[i].un32HeroTypeID 被写定
  ┌─────┴──────────────────────────────────────────┐
  ▼                                                  ▼
出场 GOAppear.obj_type_id                重连 NotifyReconnectInfo
（英雄创建循环读该座位英雄类型）          SSBattle_MsgPoster.cpp:235  set_heroid(un32HeroTypeID)
                                        SSBattle_MsgPoster.cpp:236  set_ifselected(bIfHeroChoosed)
同源佐证：SSBattle_AskHandler.cpp:339  heroinfo->set_heroid(Info->un32HeroTypeID)（hero panel）
```

**Java 主链（本轮修复后）**：

```
BattleService.bootstrapBattleWorldIfNeeded (BattleService.java:884)
  ├─ :940  sortedUsers.sort(按座位)
  ├─ :943-947  int[] assignedHeroTypeIds = heroTypeAssigner.assign(seed, sortedUsers, mapId)
  ├─ :951  applyAssignedHeroTypeIds(sortedUsers, assignedHeroTypeIds)   ← 本轮新增，回写数据侧
  │          └─ :1164-1180  heroTypeId<=0 跳过 / chosen>0 不覆盖 / 其余 setCharacterTypeId(heroTypeId)
  └─ :953-1004  英雄创建循环 → GOAppear.AppearInfo.setObjTypeId(resolveAssignedHeroTypeId(...))  (:1003)
                                                    │
                        ┌───────────────────────────┴────────────────────────────┐
                        ▼                                                          ▼
   BattleReconnectAssembler.buildReconnectInfo (:61-94)          结算路径 BattleService.java:779-781
     :79-82 heroSelected = getHeroChoosed ||                  characterTypeId>0 ? characterTypeId
            (IN_PROGRESS && characterTypeId>0)                : max(0, characterId)
     :87    setHeroid(characterTypeId)                       （回写后 AI 座位取真实 heroTypeId）
     :88    setIfselected(heroSelected)
   连带：buildHeroList 回退分支 :39-44 也读 characterTypeId（从 0 变真实值）
```

---

## 5. 算法语义 / 技术细节

### 5.1 同源字段语义

C++ 里 `un32HeroTypeID` 是**座位级**字段，不是「出场专用」也不是「重连专用」：选人阶段写定后，
所有对外组包（GOAppear 出场、NotifyReconnectInfo 重连、hero panel、HeroList）都读同一个值，
因此天然不存在「出场是真实 heroTypeId、重连却是 0」的割裂。Java 把分配结果只接到 GOAppear、
没落到 `characterTypeId`，等于把 C++ 的单字段拆成了「分配结果（临时 int[]）」与「座位字段」两份数据，
重连读取侧拿到的是后者（空值）——这就是缺陷根因。

### 5.2 回写门禁（三条，spec delta 已锁定）

`applyAssignedHeroTypeIds`（`:1164-1180`）逐座位：

- 分配数组为 null → 整体跳过（`:1165-1167`）
- `heroTypeId <= 0`（OB 位 / 异常）→ SHALL NOT 写入（`:1171-1173`）
- 真人 `characterTypeId > 0` → SHALL NOT 被覆盖（`:1174-1177`，语义为他自己选的）
- 其余座位（AI，或真人未选）→ `setCharacterTypeId(heroTypeId)`（`:1178`）

位置约束：回写在 `assign(...)`（`:943-947`）之后、GOAppear 英雄创建循环（`:953+`）之前，
保证 `characterTypeId` 与 `GOAppear.obj_type_id` 同源（spec Scenario「AI 座位被写回」）。

### 5.3 `ifselected` 判定与 SHALL NOT setHeroChoosed(true)

`BattleReconnectAssembler.java:79-82`：

```java
boolean heroSelected = BattleUserInfoUtils.getHeroChoosed(info)
    || (BattleInfoUtils.getStatus(battle) == BattleState.IN_PROGRESS
        && info.getCharacterTypeId() != null
        && info.getCharacterTypeId() > 0);
```

回写后 AI 座位 `characterTypeId > 0`，在 IN_PROGRESS 时 `heroSelected` 自然为 true，与 C++
AI 座位 `bIfHeroChoosed = TRUE`（`SSBattle.cpp:232/278`）语义一致。

`tasks.md` 1.5 裁定 **SHALL NOT 额外 `setHeroChoosed(true)`**：全库 `getHeroChoosed` 读取点共 5 处——
`BattleReconnectAssembler.java:79`（重连判定）+ `BattleService.java:249`（日志）、
`:328`（`allChosen`）、`:364`（`canSelectHero`）、`:474`（选人阶段门禁）。后 4 处仅在
SELECTING_HERO 阶段生效或只打日志，而 bootstrap 在 IN_PROGRESS 之后执行；重连判定自身已有
`IN_PROGRESS && characterTypeId > 0` 兜底。按 design 决策 4 不动 `heroChoosed` 字段。

### 5.4 连带影响（同源修正，不改协议形态）

| 位置 | 回写前 | 回写后 | 定性 |
| --- | --- | --- | --- |
| `BattleService.java:779-781` 结算路径 | `characterTypeId <= 0` 时退化 `max(0, characterId)` | 真实 heroTypeId | 连带修正，与 `GOAppear.obj_type_id` 同源；`:670-680` 另一条结算 builder 直接读 `hero.getHeroTypeId()`，不受影响 |
| `BattleReconnectAssembler.java:39-44` `buildHeroList` 回退分支 | 遍历座位读到 0 | 读到真实 heroTypeId | 同源修正，无 `canUseHeroList` 时才生效 |

---

## 6. 为什么这样设计

1. **改数据侧而非读取侧**：`BattleReconnectAssembler` 读 `characterTypeId` 与 C++ 读
   `un32HeroTypeID` 同源同理，是正确的；若改读取侧去读「分配结果 int[]」，会引入一个只存在于
   bootstrap 局部的临时数据源，重连发生在bootstrap 之后、拿不到该数组，且造成两处语义分叉。
   回写 `characterTypeId` 让出场 / 重连 / 结算 / HeroList 全部收敛到 C++ 那样的「座位单字段」。
2. **回写放在 bootstrap、不放在 assigner 内**（design 决策 1）：`BattleHeroTypeAssigner.assign(...)`
   保持纯分配（只返回 `int[]`、不碰 `BattleUserInfo`），可单测、无副作用，符合 design §8 已锁定的
   接口契约；副作用由调用方承担。
3. **只回写本次自动分配出来的座位**（design 决策 3）：真人已选 `>0` 不覆盖是对「玩家自选」语义的尊重；
   分配结果 0 不写是避免把 OB / 异常座位污染成看似有效的 0（0 是「无英雄」哨兵）。
4. **不额外置 `heroChoosed`**：见 5.3；「AI 入场即已确定英雄」由 `characterTypeId > 0` 在
   IN_PROGRESS 兜底表达即可，无需第二个标记，避免与选人阶段门禁混淆。

---

## 7. 优点 / 局限 / 坑点

- **优点**：一处回写同时修正出场/重连/结算/HeroList 四条消费链；读取侧零改动；与 C++ 单字段语义收敛。
- **局限 / 坑点 1（前瞻）**：`ifselected=true` 对 AI 座位当前不会导致客户端跳过选人（AI 不走客户端选人流程）；
  但**若将来 AI 也开放客户端选人**，`ifselected=true` 可能被客户端理解为「已确认选人」从而跳过界面，
  届时需要在 proto 或判定上区分「AI 已定」与「玩家已确认」。design §5 记录在案，本次不动。
- **坑点 2（导包/命名）**：`getHeroChoosed` 实际是 `BattleUserInfoUtils.getHeroChoosed(info)` 静态工具方法
  （`BattleUserInfoUtils.java:72`），design/tasks 简写为 `getHeroChoosed(info)`；`BattleUserInfo` 本身还有
  `getIsObserver` 等同类静态方法，二次检索时按全限定名确认，勿误判为实例方法。
- **坑点 3（行号漂移）**：proposal/design 里写的 `BattleService.java:999 setObjTypeId`、`:943-947 assign`
  等为实施中途快照；以本文实测（`:951` 回写调用、`:1003 setObjTypeId`、`:1164-1180` 方法体、
  `:779-781` 结算）为准，按只增不改保留 change 原文、不改写历史。
- **坑点 4（同源非同值场景）**：`resolveAssignedHeroTypeId`（`:1188-1194`）在分配器未装配/未覆盖时
  仍回退 `characterTypeId` 或 `10001`，回写只在 `assignedHeroTypeIds != null` 时生效；这两条路径的
  取值一致性由 `BattleHeroTypeAssigner` 的调用约束保证，不在本轮范围内。

---

## 8. Java 迁移提示

- **对齐语义**：任何「座位英雄类型」的对外下发（出场 / 重连 / hero panel / HeroList / 结算）SHALL
  读同一个座位字段（Java `BattleUserInfo.characterTypeId` ↔ C++ `un32HeroTypeID`），SHALL NOT 各自缓存
  分配结果或另立数据源。新增自动分配 / 默认英雄 / 机器人池逻辑时，SHALL 在 bootstrap 内把结果回写该字段。
- **SHALL NOT 改读取侧**去适配数据缺口；SHALL NOT 额外 `setHeroChoosed(true)`（见 5.3）。
- **刻意保留的工程化差异**：`BattleHeroTypeAssigner` 纯函数化、回写做成 bootstrap 内独立私有方法，
  是 Java 的可测性拆分，C++ 是 `CSSBattle` 内联写座位数组——数据语义一致、代码组织不同，属可接受差异。
- **回归锚点**：4 个定向测试（`BattleServiceHeroAppearNotifyTest`：S1/S2 回写+真人不覆盖、
  S3 分配0不写、S4 重连 heroid == GOAppear.obj_type_id、S5 ifselected=true）锁住 spec 的 5 个 Scenario；
  后续改动 `characterTypeId` 写点 / `buildReconnectInfo` 判定式时 SHALL 先跑这 4 例 + 真红验证
  （把回写调用传 null 后 4 例须 FAIL）。

---

## 9. 源码定位

### C++（只读原件，绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 环节 | 绝对路径:行 | 事实 |
| --- | --- | --- |
| 重连 heroid | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:235` | `pReconnectInfo->set_heroid(m_asBattleUserInfo[i].un32HeroTypeID)` |
| 重连 ifselected | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:236` | `set_ifselected(m_asBattleUserInfo[i].bIfHeroChoosed)` |
| AI 到时选英雄 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:226-232` | 随机挑选并 `:232` 置 `bIfHeroChoosed = TRUE` |
| 超时强制指派 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:269-278` | `RandomPickHero` 后 `:278` 同样置 TRUE，随后进选符文 |
| 座位字段初值 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h:94` | `un32HeroTypeID(0), bIfHeroChoosed(FALSE)`；字段声明 `:74` |
| hero panel 同源佐证 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp:339` | `heroinfo->set_heroid(Info->un32HeroTypeID)` |
| 非死代码佐证 | 同上目录 `SSBattle_MsgPoster.cpp` | `set_heroid` 全库 9 处、`bIfHeroChoosed` 11 处读写点；`SSBattle_MsgPoster.cpp:283` 另有一处按 `bIfHeroChoosed` 判定的组包 |

### Java（路径相对 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`）

| 环节 | 路径:行 | 事实 |
| --- | --- | --- |
| bootstrap 主链 | `battle/service/BattleService.java:884` | `bootstrapBattleWorldIfNeeded(...)` |
| 分配 | `battle/service/BattleService.java:943-947` | `heroTypeAssigner.assign(seed, sortedUsers, mapId)` |
| **本轮回写调用** | `battle/service/BattleService.java:951` | `applyAssignedHeroTypeIds(sortedUsers, assignedHeroTypeIds)` |
| 回写方法体 | `battle/service/BattleService.java:1164-1180` | 三条门禁 + `setCharacterTypeId` (`:1178`) |
| 出场 obj_type_id | `battle/service/BattleService.java:1003` | `GOAppear.AppearInfo.setObjTypeId(heroTypeId)` |
| 取值回退 | `battle/service/BattleService.java:1188-1194` | `resolveAssignedHeroTypeId(...)` |
| 真人选英雄写点 | `battle/service/BattleService.java:253` / `:306` | 既有 `setCharacterTypeId(heroId)` |
| 结算路径 | `battle/service/BattleService.java:779-781` | `characterTypeId > 0 ? ... : max(0, characterId)` |
| 重连读取侧 | `battle/entry/BattleReconnectAssembler.java:61-94` | `:79-82` heroSelected、`:87` setHeroid、`:88` setIfselected |
| HeroList 回退分支 | `battle/entry/BattleReconnectAssembler.java:39-44` | 遍历座位读 `characterTypeId` |
| 已选标记工具方法 | `battle/model/BattleUserInfoUtils.java:72` | `getHeroChoosed(info)`；5 处读取点见 5.3 |
| proto 契约 | `common/src/main/proto/GSToGC.proto:1682-1688` | `ReconnectInfo{ pos=1; guid=2; nickname=3; heroid=4; ifselected=5; }` |
| 测试 | `scene-server/src/test/java/.../battle/service/BattleServiceHeroAppearNotifyTest.java` | `:332` S1/S2、`:353` S3、`:370` S4、`:402` S5 |

---

## 10. 【待确认】与越界发现（规则 5 / 规则：越界只报告不改）

### 10.1 【待确认】（不得写成已验证结论）

1. **本轮未跑 Unity 真机联调（AI 座位断线重连）**：`tasks.md` 3.4 标注为可选、未勾，说明
   「以定向测试 + 全量回归替代；真机复验留待人工」。change 结论由 4 个定向测试（20 tests / 0 failures）、
   真红验证、全量 `mvn test` / `check_all.py` / `openspec validate` 支撑，**SHALL NOT** 写成
   「客户端英雄与重连前一致已验证 / 真机 heroid 一致已确认」。
2. **`ifselected` 的客户端语义边界**：真机未验证「AI 座位 `ifselected=true` 是否触发任何客户端选人态
   分支」；design §5 的前瞻风险（见第 7 节坑点 1）留待 AI 开放客户端选人时重新评估，本次不动判定。

### 10.2 越界发现（本轮仅报告，未动手改）

- 无跨模块缺陷。本轮实证范围内 C++ 原件均为有真实读写点的活代码（非死代码），Java 侧读取侧 /
  结算 / HeroList / 测试落点全部存在且与结论一致，`git status` 改动清单与 change 描述一致。
- 仅登记两类**文档滞后**（不在本轮改，按只增不改）：proposal/design 中的部分 Java 行号
  （如 `:999 setObjTypeId`、`:943-947 assign`）为实施中途快照，以本文第 9 节实测为准；
  `getHeroChoosed(info)` 为工具方法简写，全限定名见 5.3 / 第 9 节。

---

> 同步登记：`details/00-索引与写作约定.md`「02 - Battle主循环」章节新增条目（追加、CRLF）、
> `08-Java迁移代码对照表.md` §32（追加、LF）、`02-C++战斗状态机与Battle生命周期.md` §14（追加、CRLF）。
> change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本文不涉。

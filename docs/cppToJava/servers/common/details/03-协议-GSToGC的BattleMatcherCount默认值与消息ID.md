---
status: current
owner: lastwar-docs
token: proto
updated: 2026-12-05
---

# 03-协议-GSToGC 的 BattleMatcherCount 默认值与消息 ID

> 沉淀日期：2026-12-05
> 关联 change：`fix-match-matcher-count-msgid`（匹配人数刷新消息 ID）
> 本页按 server token `proto`（规则第 0 节映射：`share` / `ucore` / `proto` → `docs/cppToJava/servers/common/`）落到
> `details/`；front matter `token: proto`，与本目录 `00-索引.md`（`token: all`，索引覆盖三 token）分节对应。
> 本文只沉淀**协议契约**侧的稳定结论（proto2 default 语义、线格式、客户端分派、系统性偏差）；
> CS 侧两处下发与 `cs` token 的知识库由另一位 doc-syncer 负责 `docs/cppToJava/servers/central/`，
> 本页只作交叉引用，SHALL NOT 改写 central 目录。

---

## 背景与范围

**要回答的问题**：匹配时 AI 玩家进入房间后「当前人数 / 最大人数」不刷新，根因为什么落在
`GSToGC.proto` 的一个 `[default = ...]` 声明上？proto2 `optional enum` 不写 default 会发生什么？
帧头 msgId 与帧体 `msgid` 为什么要一致？

用户 2026-12-05 实测该症状，全库定位到协议层偏差：C++ 原件的 `BattleMatcherCount.msgid` 带
`[default = eMsgToGCFromGS_NotifyBattleMatherCount]`（枚举值 130），C++ 下发用 `msg.msgid()` 作为
帧头 msgId，客户端只在 case 130 处理人数刷新；而 Java `common/src/main/proto/GSToGC.proto` 的
同一字段原本缺 default，生成类默认取枚举首值 0（`eMsgToGCFromGS_Begin`），两处下发据此把
帧头与帧体都写成 0，客户端收不到 130，人数永远不刷新。

本页覆盖：`GSToGC.proto` 的枚举 / `BattleMatcherCount` 消息契约、proto2 默认值规则、线格式约束、
C# 客户端分派链、本轮 Java 侧修正与定向测试，以及「普遍缺 default」的系统性偏差留档。

**不覆盖**：`MatchListVsAI` / `MatchRoomNomal` 的人数计算与下发时机（属 `cs` 主题）；
26 个 proto 的方向 / MsgID 全景表（`00-索引.md` 待沉淀主题）；协议生成链路（`ThirdFunc/MsgLists/*.pb.h`）。

---

## 结论摘要

1. **C++ 契约**：`GSToGC.proto:129` 定义 `eMsgToGCFromGS_NotifyBattleMatherCount = 130`；
   `:511-516` 的 `message BattleMatcherCount` 中 `:513` 为
   `optional MsgID msgid = 1 [default = eMsgToGCFromGS_NotifyBattleMatherCount];`，
   另有 `count`（`:514`）/ `maxcount`（`:515`）。枚举首值 `:5` 为 `eMsgToGCFromGS_Begin = 0`。
2. **proto2 规则**：proto2 `optional` 枚举字段未写 `[default = ...]` 时，默认值取**枚举首个值**；
   本枚举首值即 0（`eMsgToGCFromGS_Begin`）。C++ 正是靠 proto 里的 default 让 `msg.msgid()` 返回 130，
   C# 生成类同理有 `DefaultValue(eMsgToGCFromGS_NotifyBattleMatherCount)`。
3. **线格式约束**：客户端↔服务器帧为小端 LE 4 字节长度帧 + `[int32LE msgId][protobuf payload]`；
   **帧头 msgId 与帧体 `msgid` 需一致**。服务器↔服务器用 `ServerMessage(msgId, payload)`，两种线格式不可混用
   （见 `00-索引.md`「已知事实」）。C++ `PostMsgToAll(msg, msg.msgid())` 直接以帧体 `msgid` 作帧头 msgId，
   是「一致性」在 C++ 侧的体现，也解释了为何 C++ 必须在 proto 里写 default。
4. **客户端分派**：`CGLCtrl_GameLogic_MsgHandler.cs:374` 的
   `case (Int32)GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount:`（即 case 130）调
   `OnNetMsg_NotifyMatchNumber(stream)`（`:986-995`）广播 `eGameEvent_MatchNumber(count, maxcount)`，
   `TeamMatchSearchingWindow` 订阅后写 `cur/max`。帧头不是 130 就没有任何 handler。
5. **本轮修正**：Java `common/src/main/proto/GSToGC.proto:134` 本就有同一枚举值 130，缺的只是 default；
   本轮把 `:518` 从 `optional MsgID msgid = 1;` 补为
   `optional MsgID msgid = 1 [default = eMsgToGCFromGS_NotifyBattleMatherCount];`（与 C++ 原件声明一致）。
   改动前生成类构造器 `msgid_ = 0`，改动后 `msgid_ = 130`；两处下发同时改 130 并显式 `setMsgid(...)`，
   **不依赖隐式默认**。
6. **生成链路**：改 proto 后需 `mvn install -pl common`（或 `-am` 触发重新生成），否则其它模块看不到新默认值。
7. **不是「全库已对齐」**：用户裁定 Java `GSToGC.proto` 相对 C++ **普遍缺 `[default = ...]`**，本轮只补
   `BattleMatcherCount` 一处，其余是已知系统性偏差、留档不改。详见文末【已知系统性偏差 / 待确认】。

---

## 关键类与职责

| 类 / 文件 | 层次 | 职责 |
| --- | --- | --- |
| `ThirdFunc/ProtoFile/GSToGC.proto`（C++ 原件） | 协议契约唯一真相 | 定义 `MsgID` 枚举与 `BattleMatcherCount` 消息，含 `msgid` 的 default 声明 |
| `common/src/main/proto/GSToGC.proto`（Java） | 移植目标契约 | 与 C++ 同名枚举 / 消息；本轮补齐 `BattleMatcherCount.msgid` 的 default |
| `GSToGC.MsgID`（生成枚举） | 消息 ID | `eMsgToGCFromGS_NotifyBattleMatherCount = 130`；首值 `eMsgToGCFromGS_Begin = 0` |
| `GSToGC.BattleMatcherCount`（生成类） | 人数刷新 payload | `msgid`（默认 130）+ `count` + `maxcount`；`newBuilder().build().getMsgid()` 反映 default |
| `CGLCtrl_GameLogic_MsgHandler`（C# 客户端） | 按帧头 msgId 分派 | case 130 → `OnNetMsg_NotifyMatchNumber` |
| `Assets/ProtobuMsg/GSToGC.cs`（C# 生成产物） | 客户端契约镜像 | `_msgid` 默认 `eMsgToGCFromGS_NotifyBattleMatherCount`，`ProtoEnum Value=130`；不作契约依据 |

> C# 侧 `unity_lastwar/Assets/ProtobuMsg/` 是生成产物，按 `00-索引.md`「约定」不作契约依据，
> 本页只用它交叉印证「default 决定 `_msgid` 初值」。

---

## 核心函数与调用链（主链）

### C++ 原件（只读，绝对路径）

```
C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:129
  eMsgToGCFromGS_NotifyBattleMatherCount = 130;
:511-516  message BattleMatcherCount {
    :513  optional MsgID msgid = 1 [default = eMsgToGCFromGS_NotifyBattleMatherCount];
    :514  optional int32 count = 2;
    :515  optional int32 maxcount = 3;
          }

C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchList_VsAI.cpp
  :19-23 / :35-39 / :90-94  GSToGC::BattleMatcherCount msg;
                             msg.set_count(mUserCount);
                             msg.set_maxcount(mMapLogicCfg->PlayerModel[0]);
                             PostMsgToAll(msg, msg.msgid());   ← 帧头 msgId 取自帧体 msgid（默认 130）
  （CMatchList_Nomal.cpp:132-134 / :155-157 / :206-208 同构，count 带 mMustCount 下限、maxcount 为 SeatCount）
```

`PostMsgToAll(msg, msg.msgid())` 全库共 11 处命中、集中在两个 `CMatchList*`，**确有生产调用点**
（非 C++ 死代码），满足「判定值得移植前先确认调用点」。`msg.msgid()` 能返回 130 的前提就是 proto 里的 default。

### 客户端分派链（C# 只读）

```
[帧] int32LE msgId = 130 + protobuf payload(BattleMatcherCount: msgid=130, count, maxcount)
  → CGLCtrl_GameLogic_MsgHandler.cs:374  case (Int32)GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount
  → :986-995  OnNetMsg_NotifyMatchNumber(stream) 广播 eGameEvent_MatchNumber(count, maxcount)
  → TeamMatchSearchingWindow.cs:56/116  订阅，ChangeMatchNumber(cur, max) 写当前人数
```

### Java 修正链（本轮落地）

```
common/src/main/proto/GSToGC.proto:518
  optional MsgID msgid = 1 [default = eMsgToGCFromGS_NotifyBattleMatherCount];
  →（mvn install -pl common 重新生成）GSToGC.java:37822  msgid_ = 130;
central-server/.../match/list/MatchListVsAI.java:35-36 / :178 / :182
  BATTLE_MATCHER_COUNT_MSG_ID = ...NotifyBattleMatherCount_VALUE;  setMsgid(...NotifyBattleMatherCount);
  postMsgToAll(BATTLE_MATCHER_COUNT_MSG_ID, msg.toByteArray());
central-server/.../match/list/MatchRoomNomal.java:33-34 / :280 / :288  同构
  count / maxcount 计算与 PostMsgToAll 时机逐字不变
```

---

## 算法语义 / 技术细节

### proto2 optional enum 的默认值规则

- 字段声明带 `[default = X]` → `getXxx()` 未显式 set 时返回 X。
- 字段声明不带 default → 返回**枚举首个值**（按声明顺序的 first value），本枚举即
  `eMsgToGCFromGS_Begin = 0`（`GSToGC.proto:5`）。
- 本轮偏差正由此产生：Java proto `:134` 有 130 这个枚举值，但 `BattleMatcherCount.msgid` 没写 default，
  生成类构造器把 `msgid_` 初始化为 0；`MatchListVsAI` 的类注释曾把「无对应枚举、C++ 取默认值 0」
  当成既有结论写进注释，属把 protobuf 生成行为误记成 C++ 语义。

### 帧头 / 帧体一致性

- 客户端↔服务器：`[int32LE msgId][protobuf payload]` 承载在外层 LE 4 字节长度帧里；
  分派只认帧头 msgId（`CGLCtrl_GameLogic_MsgHandler.cs:374` 的 case 130）。
- 帧体 `BattleMatcherCount.msgid` 必须与帧头一致；C++ 用 `msg.msgid()` 作帧头天然保证一致，
  Java 侧本轮把 `BATTLE_MATCHER_COUNT_MSG_ID`（帧头）与 `setMsgid(...)`（帧体）同时改为同一枚举，
  避免只改一侧造成「帧头 130 / 帧体 0」或反之的隐性分裂。
- 服务器↔服务器线格式是 `ServerMessage(msgId, payload)`，与客户端帧不可混用。

### 定向测试与源码锁

`central-server/src/test/.../match/list/BattleMatcherCountMsgIdTest.java`（新增，本轮）：

- `protoDefaultIsMatcherCountMsgId`：`130 == ...NotifyBattleMatherCount_VALUE`、
  `newBuilder().build().getMsgid()` 为 `...NotifyBattleMatherCount` 且 ≠ `eMsgToGCFromGS_Begin`
  （即「proto default 为 130、不再是 0」）。
- `vsAiBroadcastsMatcherCount` / `nomalRoomBroadcastsMatcherCount`：帧头 130 广播、帧体 `msgid` 130、
  `count` / `maxcount` 语义不变、不含 `eMsgToGCFromGS_Begin_VALUE`(0)。
- `sourceLock`：读 `common/src/main/proto/GSToGC.proto` 的 `message BattleMatcherCount` 块断言
  `[default = ...]`，并对两处调用点断言 `..._VALUE` 与 `.setMsgid(...)` 且 SHALL NOT 回退到
  `eMsgToGCFromGS_Begin`——回退到 0 即 FAIL。

---

## 为什么这样设计

1. **消息 ID 就是 proto 枚举值**：`00-索引.md` 已载「26 个 proto2 定义，协议契约唯一真相；消息 ID
   就是 proto 枚举值」。default 不是可有可无的注释，而是决定生成类初值与帧头 msgId 的契约一部分。
2. **C++ 把帧头绑定到帧体**：`PostMsgToAll(msg, msg.msgid())` 让「帧头 / 帧体一致」由 proto default 统一保证，
   无需在业务代码里重复写 130；Java 侧本轮仍显式 `setMsgid(...)`，服从「不依赖隐式默认」的稳健取向。
3. **只补一处、不全量对齐**：按用户裁定，本轮只让 `BattleMatcherCount` 与 C++ 原件逐字一致，
   把其余字段缺 default 当**已知系统性偏差留档**，避免一次改动扩散到 26 个 proto 的全部消息。
4. **冻结线格式**：只补 proto2 的 default 声明与修正消息 ID，不改字段结构（`count` / `maxcount` 与下发时机不变）。

---

## 优点 / 局限 / 坑点

- **优点**：把「proto2 未写 default → 取枚举首值 0」这一生成行为与「帧头 130 才分派」的客户端事实
  收口为可复用协议条目；源码锁把 default 与两处调用点绑成同一回归面，回退即 FAIL。
- **局限**：本轮只补一个消息；其余字段缺 default 仍是系统性偏差（见下），SHALL NOT 写成「全库 proto 已对齐」。
  帧头 / 帧体一致性目前只有本消息的定向测试与源码锁，没有通用门禁。
- **坑点 1 —— 枚举里「有 130」不等于「字段 default 是 130」**：`:134` 有枚举值，但 `msgid` 不写 default
  仍取首值 0；排查时须看字段声明，不能只看枚举。
- **坑点 2 —— 帧头与帧体必须同改**：只改 `BATTLE_MATCHER_COUNT_MSG_ID` 或只改 `setMsgid` 都会造成
  帧头 / 帧体分裂，客户端分派或 payload 解析任一侧失效。
- **坑点 3 —— 改 proto 后必须重装 common**：不跑 `mvn install -pl common`，`common/target/generated-sources`
  仍是旧生成类（`msgid_ = 0`），其它模块看不到新默认值，定向测试也会失败。
- **坑点 4 —— 别把生成产物当契约依据**：`unity_lastwar/Assets/ProtobuMsg/GSToGC.cs` 与
  `common/target/generated-sources/.../GSToGC.java` 都是生成产物，只作交叉印证，契约以 `.proto` 为准。

---

## Java 迁移提示

1. 新增 / 修订 `optional MsgID msgid` 字段 SHALL 与 C++ 原件的 `[default = ...]` 声明一致；
   SHALL NOT 依赖「枚举首值」当默认。
2. 下发时帧头 msgId（`postMsgToGc` / `postMsgToAll` 的整数参数）与帧体 `setMsgid(...)` SHALL 取同一枚举，
   且代码显式 `setMsgid`，不依赖 proto 隐式默认；`count` / `maxcount` 等字段语义与下发时机不动。
3. 改 proto 后 SHALL `mvn install -pl common` 重新生成，再验证其它模块拿到新默认值。
4. 定向测试 SHALL 同时覆盖「生成类 default」「帧头 / 帧体 msgid」「字段语义不变」，并配源码锁防回退。
5. 后续若要处理其余字段缺 default，SHALL 另开 change 逐项对照 C++ 原件，SHALL NOT 在本轮顺手全量补齐。

---

## 源码定位

C++（**只读，绝对路径**；行号以 `grep -n` / Read 实测为准）：

| 文件（绝对路径） | 语义出处 |
| --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:5` | `eMsgToGCFromGS_Begin = 0;`（枚举首值） |
| `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:129` | `eMsgToGCFromGS_NotifyBattleMatherCount = 130;` |
| `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:511-516` | `message BattleMatcherCount`，`:513` 的 default、`:514` `count`、`:515` `maxcount` |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchList_VsAI.cpp:19-23/:35-39/:90-94` | 构造 `BattleMatcherCount` 后 `PostMsgToAll(msg, msg.msgid())` |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchList_Nomal.cpp:132-134/:155-157/:206-208` | 同构下发，`count` 带下限、`maxcount` 为 `SeatCount` |

C# 客户端（只读，绝对路径）：

| 文件（绝对路径） | 语义出处 |
| --- | --- |
| `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:374` / `:986-995` | case 130 分派 → `OnNetMsg_NotifyMatchNumber` |
| `C:/lastWar/Server_2015021/unity_lastwar/Assets/ProtobuMsg/GSToGC.cs:1529/:1531/:7945-7946` | 生成产物：`_msgid` 默认 130、`ProtoEnum Value=130`（生成产物，不作契约依据） |

Java（现行落点，路径相对 `java_last-war/`）：

| 文件 | 落点 |
| --- | --- |
| `common/src/main/proto/GSToGC.proto:134` / `:516-521` | 枚举值 130；`message BattleMatcherCount`，`:518` 本轮补 default |
| `common/target/generated-sources/protobuf/java/.../gs/gstogc/GSToGC.java:37822` | 生成类 `BattleMatcherCount` 构造器 `msgid_ = 130;`（改动前为 `0`） |
| `central-server/.../match/list/MatchListVsAI.java:35-36` / `:178` / `:182` | 帧头 `..._VALUE`(130) / `setMsgid(...)` / `postMsgToAll` |
| `central-server/.../match/list/MatchRoomNomal.java:33-34` / `:280` / `:288` | 同构 |
| `central-server/src/test/.../match/list/BattleMatcherCountMsgIdTest.java` | 定向测试：default 130 / 帧头帧体 130 / 字段语义 / 源码锁 |
| change `fix-match-matcher-count-msgid`（归档后位于 `openspec/changes/archive/`） | 本轮 change（proposal / design / spec delta / tasks） |

---

## 【已知系统性偏差 / 待确认】（用户裁定，SHALL NOT 写成已闭环）

1. **Java `GSToGC.proto` 相对 C++ 普遍缺 `[default = ...]`**：本轮只补 `BattleMatcherCount` 一处，
   其余是**已知系统性偏差、留档不改**。实证：重新生成后的 `GSToGC.java` 里其它消息
   （如 `NotifyUpdateAllTask`:3062-3065）仍是 `msgid_ = 0`；`git diff` 显示本轮 proto 只改 `:518` 一行。
   SHALL NOT 写成「全库 proto 已对齐 / 所有消息 default 已补齐」。其余字段 SHALL 另开 change
   逐项对照 C++ 原件处理。
2. **26 个 proto 的方向 / MsgID 全景表与数值重叠清单**尚未沉淀（`00-索引.md` 待沉淀主题），
   本页只覆盖 `GSToGC.proto` 单条消息；其余 proto 是否同样普遍缺 default 未做全量核对 →【待确认】。
3. **帧头 / 帧体一致性的通用门禁缺失**：目前只有本消息的定向测试 + 源码锁，没有覆盖所有 GS→GC 消息的
   一致性校验，是否补通用门禁 →【待确认】。
4. **归档引用按「只增不改」冻结**：`openspec/changes/archive/` 里如有历史文字涉及本消息 ID，
   SHALL NOT 改写；本轮结论以本页与本轮 change 为准。

---

## 越界发现（本轮仅报告，未动手改）

- **`cs` token 的知识库由另一位 doc-syncer 负责** `docs/cppToJava/servers/central/`：
  `MatchListVsAI` / `MatchRoomNomal` 的下发主链与人数的对齐状态 SHALL 登记到那里，本页只作交叉引用，
  未写入 / 未改动 central 目录任何文件。
- **openspec 产物属主 agent 单点动作**：实现与定向测试已由 `git status` + 全库 grep 实证落地，
  tasks 勾齐、design 实施复核、归档与 delta spec 同步由主 agent 执行；本 doc-syncer 不改 openspec 产物。
- **生成产物不是契约依据**：`common/target/generated-sources/...` 与 `unity_lastwar/Assets/ProtobuMsg/`
  均为生成产物，本页仅用其实证 default 生效，未作契约来源。
- 其余模块（战斗结束、AOI、技能、心跳等）不在本轮 `proto` 主题范围，未做检查。

---

## 后续核对结论（2026-12-05）：系统性偏差全量闭环（change `align-proto-msgid-defaults`）

> 本节按「只增不改、末尾追加」登记上文结论的后续状态；既有各节原文保留、不重写、不重编号。
> 上文【已知系统性偏差 / 待确认】**第 1 条**（「Java `GSToGC.proto` 相对 C++ 普遍缺
> `[default = ...]`，本轮只补一处、其余留档不改，SHALL NOT 写成全库已对齐；其余字段 SHALL 另开
> change 逐项对照」）是**上一轮 `fix-match-matcher-count-msgid` 的状态留档**，按留档处理、不改写；
> 本轮 change `align-proto-msgid-defaults` 已按「另开 change 逐项对照 C++ 原件」把该
> 系统性偏差**全量闭环**，以本节与 `details/04-协议-消息ID默认值全量对齐与源码锁.md` 为准。
> server token 仍为 `proto`（`ThirdFunc/ProtoFile/` → `common/`）。

### 全量实测口径（闭环前 → 闭环后）

- 两侧各 26 个 proto、1619 个字段逐文件一致（无 TYPE_DIFF / KEY_DIFF）；C++ 410 处
  `[default = ...]`、Java 补齐前 2 处（本页上一轮补的 `BattleMatcherCount.msgid` +
  `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GCToSS.proto:195` 的
  `optional int32 removeid = 2[default = -1];` 存量），差异 **408 处全部单向为「C++ 有、Java 无」**，
  无值不一致。
- 408 处全是消息 ID 字段：字段名 `msgid` 247 / `msgnum` 90 / `mgsid` 71；类型
  `MsgID` 277 / `MsgNum` 88 / `MsgId` 43；值全是枚举常量。文件分布 top5 =
  `GSToGC` 154、`GCToCS` 55、`CSToSS` 43、`SSToCS` 35、`GCToSS` 31；26 个文件全覆盖。

### 枚举首值口径（本页单点结论的全量推广）

- 各 proto 枚举首值是**各自方向**的 `eMsgTo..._Begin`，不是全局 0：实测
  `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:5` 的
  `eMsgToGCFromGS_Begin = 0`、`.../GCToSS.proto:5` 的 `eMsgToGSToSSFromGC_Begin = 16384`、
  `.../CSToSS.proto:4` 的 `eMsgToSSFromCS_Begin = 16384`、`.../GCToCS.proto:5` 的
  `eMsgToGSToCSFromGC_Begin = 8191`、`.../SSToCS.proto:5` 的 `eMsgToCSFromSS_Begin = 8192`。
- 本页「proto2 未写 default → 取枚举首值」的规则在全量下仍是同一条，但首值随方向变；
  408 处中 **401 处 default ≠ 首值**（补齐前生成类初值即错的），7 处相等属无害。含本页已补
  那一处的全量 409 个消息 ID 字段口径是 402 ≠ 首值 / 7 相等。
- 生成类实证：`common/target/generated-sources/.../CSToSS.java:41174` 的 `CreateBattle` 构造器
  补齐前 `msgid_ = 16384`、补齐后 16500（`eMsgToSSFromCS_CreateBattle`，见
  `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/CSToSS.proto:55`、`:436-438`）。
  这正是本页「补齐前 `msgid_ = 0`」结论在其它方向的同构表现。

### 实施与源码锁（可复用结论）

- 按 `(message, field, tag)` 精确映射，从 C++ 只读原件逐字补齐 408 处 `[default = ...]`，
  保持 `= N[default = X]` 写法、CRLF 行尾、字段顺序与注释不变；`mvn install -pl common` 重新生成。
  补齐后两侧均为 1619 字段 / 410 default / 409 个消息 ID 字段且全部带 default，**零差异**。
- 12 个构造点补显式设置：`gate-server/.../handler/SimpleLoginHandler.java:109` 的
  `GSToGC.AskRet` 1 处 `.setMsgid(...)`，`scene-server/.../ai/robot/*Action.java` 11 处
  `GCToSS.*` 的 `.setMsgnum(...)`；帧头 msgId、其它字段与下发时机不变。仍服从本页
  「不依赖隐式默认 / 帧头帧体同枚举」的迁移提示。
- 新增源码锁
  `common/src/test/java/com/gzc/just/play/last/war/common/proto/ProtoMsgIdDefaultAlignmentTest.java`：
  内嵌 409 条基线（SHALL NOT 依赖外部只读目录在 CI 上存在），断言 26 文件 / 1619 字段 /
  410 default / 409 消息 ID 字段、default 枚举在对应枚举中定义、12 个构造点显式设置；
  实测「删任一 default」「去掉任一显式 set」均真红。本页原有的
  `BattleMatcherCountMsgIdTest` 定向测试仍保留、不改写。
- 分批验证口径：批 1 `mvn install -pl common -DskipTests` + `mvn -pl common test`；
  批 2 `mvn -pl gate-server -am test` / `mvn -pl scene-server test`；批 3 `mvn test`（8 模块）、
  `python scripts/ci/check_all.py` 12 步、`openspec validate --changes --specs` 全绿。
  改 proto 后须 `mvn install -pl common` 仍是本页「坑点 3」，本轮沿用。

### 与上文【待确认】的对应关系

- 第 1 条已闭环（本节与 `details/04`），按留档处理、原文不改写。
- 第 2 条「26 个 proto 方向 / MsgID 全景表与数值重叠清单」仍属【待确认】，本轮未沉淀。
- 第 3 条「帧头 / 帧体一致性通用门禁」：源码锁已覆盖「default 存在且逐字一致 + 12 个构造点
  显式 set」，但是否另建覆盖全部构造点的通用门禁仍属【待确认】。
- 第 4 条「归档引用按只增不改冻结」：本轮未改 `openspec/changes/archive/` 任何历史文字。

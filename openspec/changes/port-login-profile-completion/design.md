# Design（2026-12-05 · 登录创角补全链路）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 客户端触发 | Unity `CGLCtrl_GameLogic_MsgHandler.cs:3661-3682`：`UserBaseInfo.nickname.Count() > 1` 进大厅，否则 `sGUID > 0` 广播 `eGameEvent_InputUserData` 进补充信息界面；`UserInfoWindow.cs` 有输入框、性别、头像、`RandomName` 按钮（本地 `RandomNameData.Instance.GetRandName()`），提交走 `CGLCtrl_GameLogic.GameCompleteBaseInfo` → `GCToCS.CompleteInfo`（nickname/headid/sex） |
| Java 现状 | `UserStatusService.handleUserLogin` 给新用户 `setNickname("Nick_" + name)`；`sendLoginSuccess` 用 `user.getUsername()` 兜底昵称；客户端因此永远不弹创角界面 |
| C++ 补全链 | `CSUserMgr_GCMsg.cpp:33-108`：非空 → `size() > c_n32DefaultNickNameLen(32)` → `CheckInvalidWorld` → AI 名字表冲突 → `m_AllNickNameSet` 冲突 → `GetUserByNetInfo` → `ChangeUserDbData(Sex/HeaderId)`、`ChangeUserNickName`、`SynUser_UserBaseInfo`、`PostCSNotice`、`DBPoster_UpdateUser`、日志、`PostMsgToGC_AskReturn` |
| 错误码 | `FBAll_Const.h` 从 `eEC_Begin = -131072` 连续递增：`eEC_NullUser=-131055`、`eEC_NickNameCollision=-130909`、`eEC_NickNameNotAllowed=-130861`、`eEC_NickNameTooShort=-130757`、`eEC_DiamondNotEnough=-130771`；客户端 `PreDefine.cs` 的 `eEC_NullUser` / `eEC_NickNameCollision` 与之逐字一致 |
| 昵称唯一集 | `CSUserMgr.cpp:106-128` `ChangeUserNickName`（erase 旧值、insert 新值并 Assert、写 DB）；`:526-533` `DBAsynLoadAccount` 启动时 `m_AllNickNameSet.insert(pAccount.nickname())` |
| 改名 8286 | `CSUserMgr_GCMsg.cpp:590-648`：长度 <3 → `eEC_NickNameTooShort`；唯一集冲突 → `eEC_NickNameCollision`；钻石不足 20 → `eEC_DiamondNotEnough`；扣 20 钻、`PostMsgToGC_NotifyNewNickname`、`ChangeUserNickName`、通知在线好友、`SynCurDiamond`、日志 |
| 改头像 8500 | `CSUserMgr_GCMsg.cpp:577-588` → `CSUser.cpp:1050-1071` `AskChangeheaderId`：`ChangeUserDbData(HeaderId)`、`PostMsgToGC_NotifyNewHeaderid`、通知在线好友、日志 |
| 敏感词 | `CSUserCfgMgr.cpp:781-822` `LoadInvalidWordCfg` 读 `./CSConfig/NamedFilterWorld.ini`（27 个空白分隔特殊字符），`CheckInvalidWorld` 用子串包含判定；文件为 ASCII + CRLF |
| 路由缺口 | `ReportGCMsgHandler` 只有 8195/8280/8284/8285/8287/8240；`CentralMessageForwarder` 的 `@GcForward` 白名单缺 8286 与 8500；`GSToGC.proto` 已有 `NotifyNewNickname` / `NotifyNewHeaderid` / `UserBaseInfo` |
| Java 侧基础设施 | `StatusRepository` 只有 save/findById/findByUsername/deleteById/existsById；`UserStatusService` 已有 `ConcurrentHashMap` 进程级注册表与 `getOnlineFriends`，`addUserGems` 可扣钻；无公告体系、无 SNS 列表下行 |
| 知识库 | `移植文档沉淀规则.md`：token `cs` → `docs/cppToJava/servers/central/` |

## 决策

### D1 · 创角触发与 UserBaseInfo

- 新用户不写占位昵称（`nickname` 留空）；`sendLoginSuccess` 下发 `getNickname()` 原值
  （null 视为空串），不再用 `username` 兜底；`headid`/`sex` 仍下发 DB 原值。
- 老用户语义不变；`SynUser_UserBaseInfo` 在补全成功后重新下发同一份消息。

### D2 · 配置与唯一集

- 复制 `NamedFilterWorld.ini` 到 `central-server/src/main/resources/CSConfig/`，
  由 `CsUserCfgManager` 增加 `loadInvalidWordCfg()` / `checkInvalidWorld(String)`，
  语义逐字复刻（空白分隔、子串包含）。
- `StatusRepository` 增 `findAllNicknames()`（只查 nickname 列），
  `UserStatusService.init()` 加载进 `Set<String> allNickNames`（与 `nameIndex` 同类
  进程级容器，登记在既有线程基线内），`ChangeUserNickName` 时 erase 旧值 / insert 新值。
- AI 名字表冲突复用 `AiRobotNameCfgManager.containsAiRobotName(...)`（change 1 已提供），
  需把它注入 `UserStatusService.configure(...)` 或构造参数。

### D3 · 补全信息校验链

`handleCompleteUserInfo` 按 C++ 顺序实现，错误码用 `UserProfileConsts` 的真实值，
失败即 `sendAskRet(8195, code)`；成功后写性别/头像/昵称、维护唯一集、重新下发
`UserBaseInfo`、落库与日志。
`PostCSNotice` 的公告体系在 Java 侧无等价实现，SHALL 显式留【待确认】段落，
SHALL NOT 静默略过或自造公告表。

### D4 · 改名与改头像

- `CentralMessageForwarder` 的 `@GcForward` 加 8286 / 8500；
  `ReportGCMsgHandler` 加两个分支，反序列化 `GCToCS.ChangeNickName` /
  `AskChangeheaderId` 后委托 `UserStatusService`。
- 改名：长度 <3 / 唯一集冲突 / 钻石 <20 依次判错并 `AskRet`；成功后扣钻、
  下发 `GSToGC.NotifyNewNickname`、更新唯一集与 DB、通知在线好友（Java 侧若有等价）、
  `SynCurDiamond` 等价下行。
- 改头像：写 `headId`、下发 `GSToGC.NotifyNewHeaderid`、落库与日志。
- 在线好友 SNS 列表下行无 Java 等价实现，同样留【待确认】。

### D5 · 测试、验证与知识库

补创角触发、校验链顺序与错误码、唯一集维护、改名扣钻、改头像、两处消息路由的
定向测试；`mvn test` + `check_all.py` 12 步 + `openspec validate --changes` 全绿。
tasks 勾齐后按 `cs` token 派 `doc-syncer` 回写知识库再归档。

## Risks / Trade-offs

- **[错误码]** Java 既有 AskRet 用小整数（1/2…），本 change 只在创角相关消息改用
  C++ 真实负值，其它服务不动；`CentralMatchConsts` 的既有【待确认】不扩大。
- **[公告与好友通知]** Java 侧无 `GameNotice` / `SynUserSNSList` 等价实现，按
  `移植文档沉淀规则.md` 规则 5 留【待确认】，SHALL NOT 写成已对齐。
- **[随机名字]** 客户端本地 `RandomNameData` 完成，服务端不改名表；本 change 只需
  让创角界面出现并正确处理 `CompleteInfo`。
- **[线程]** `UserStatusService` 进程级容器沿用既有 `ConcurrentHashMap` 基线，
  不在业务类新增锁 / volatile / Atomic*。

## 架构原则对照

- SRP：校验、唯一集、下行各自内聚；A1/A2 进程级单例由显式装配持有。
- A10：一文件一主体、无 lambda / 方法引用 / 匿名类 / 嵌套类型 / switch。
- 路由唯一归属：新增两个 msgId 各自只有一个 `@GcForward` + 一个 CS handler 分支。

## Migration Plan

1. 创角触发与配置/唯一集 → 2. 补全校验链 → 3. 改名/改头像路由与下行 →
4. 测试、知识库、12 步门禁 → 5. 归档同步主 spec。仅本地 commit，不 push。

## 实施复核（2026-12-05 · 连续执行后）

### 实测与方案订正

| 项 | 实施结果 |
|---|---|
| 创角触发 | 新用户不再写 `"Nick_"+name`，`sendUserBaseInfo` 从 `sendLoginSuccess` 抽出并下发 `getNickname()` 原值（null → 空串）；补全成功后复用同一方法重新下发 |
| 配置与常量 | 复制 `NamedFilterWorld.ini`（ASCII+CRLF、27 个空白分隔特殊字符）；`CsUserCfgManager` 增 `loadInvalidWordCfg` / `checkInvalidWorld`；`CsConfigConsts` 增路径；新建 `UserProfileConsts`（C++ 错误码与长度/费用） |
| 唯一集 | `StatusRepository.findAllNicknames()` + `JdbcStatusRepository` / `JpaStatusRepository` 两实现；`UserStatusService.init()` 加载 `ConcurrentHashMap.newKeySet()`，`changeUserNickName` erase 旧值 / insert 新值 |
| 装配 | `AiRobotNameCfgManager` 与 `CsUserCfgManager` 经 `CentralServiceConfiguration.userStatusService(...)` / `UserStatusService` 构造器显式注入（`CsUserCfgManager` 复用既有字段，未新增重复字段）；启动壳与测试构造点同步 |
| 校验链 | `validateCompleteInfo` 逐字复刻六项顺序，错误码用 C++ 真实负值；成功路径写性别/头像/昵称、落库、重下发 `UserBaseInfo` |
| 长度口径 | 复核发现 C++ `std::string::size()` 是 UTF-8 字节、Java `String.length()` 是 UTF-16 码元；改 `utf8Length(...)` 逐字节对齐，补 11 个中文字=33 字节的断言 |
| 下行补齐 | 除 `NotifyNewNickname`(229) / `NotifyNewHeaderid`(231) 外，复核补齐 C++ `SynCurDiamond` 的 `NotifyCurDiamond`(123)；抽出 `sendToClient(...)` 统一下发 |
| 路由 | `CentralMessageForwarder` 的 `@GcForward` 加 8286 / 8500；`ReportGCMsgHandler` 加两个常量、分支与反序列化委托 |
| 未对齐项 | `PostCSNotice` 的 GameNotice 公告体系与在线好友 `SynUserSNSList` 下行在 Java 侧无等价实现，按规则 5 在 design 与知识库显式留【待确认】 |

### 验证

- `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes` 全绿。
- `UserProfileCompletionTest`：新用户空昵称触发、六项校验与错误码、成功路径唯一集与
  `UserBaseInfo` 重下发、改名长度/冲突/钻石/扣钻/三条 Notify、改头像、8286/8500 路由
  与「不回退 username 兜底」源码锁。
- 按 `cs` token 派 `doc-syncer` 回写 `details/05-*.md` 与索引；主 agent 复核后
  修正 UTF-8 字节口径并订正文档与索引的过时结论。

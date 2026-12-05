# Proposal: 移植登录创角补全链路

## Why

用户 2026-12-05 实测：Java 项目登录上来没有 C++ 服务器的输入角色名字、选性别、
选头像、随机名字功能。实测定位到两处根因：
- `UserStatusService.handleUserLogin` 给新用户直接写 `nickname = "Nick_" + name`，
  `sendLoginSuccess` 又用 `username` 兜底；而 Unity 客户端
  `OnNetMsg_NotifyUserBaseInfo`（`CGLCtrl_GameLogic_MsgHandler.cs:3661-3682`）以
  `nickname.Count() > 1` 判断已有昵称，否则广播 `eGameEvent_InputUserData` 进入
  补充玩家信息界面（`UserInfoWindow.cs` 的输入名字/性别/头像/随机名按钮，
  随机名走本地 `RandomNameData`）。Java 侧因此永远不弹创角界面。
- `ReportGCMsgHandler` 只有 8195 补全信息路由，缺 8286 改名与 8500 改头像；
  Gate 的 `@GcForward` 白名单也没有这两个 ID；`handleCompleteUserInfo` 只有
  「非空则赋值 + 落库 + 回 0」，完全没有 C++ `CSUserMgr_GCMsg.cpp:33-108` 的校验链。

用户裁定：三项症状各建一个独立 change、连续做完。本 change 是第二个，复用
`ai-robot-identity` spec 的名字表做昵称冲突校验。

## What Changes

- 新用户注册不写占位昵称，`UserBaseInfo` 下发 DB 原值（空昵称），让客户端弹出
  创角界面；老用户语义不变。
- 复制 C++ `conf/CSConfig/NamedFilterWorld.ini`（27 个非法字符）到 Java resources，
  新增敏感词校验。
- 完整复刻 `OnMsgFromGC_AskComleteUserInfo`：非空/长度 ≤32/非法字符/AI 名字冲突/
  昵称唯一集冲突/空用户，错误码使用 C++ `EFBAllErrorCode` 真实值；
  成功后写性别、头像、昵称、维护唯一集、重新下发 `UserBaseInfo`、落库与日志。
- 补齐 8286（`AskChangeNickName`）与 8500（`AskChangeheaderId`）的 Gate 转发与
  CS 路由及实现：长度 <3 / 唯一集冲突 / 20 钻石 / 扣钻、
  `NotifyNewNickname` / `NotifyNewHeaderid`、唯一集更新、在线好友通知（若有等价），
  并下发 `AskRet`。
- 昵称唯一集由 `UserStatusService` 在登录加载 / 改名 / 补全时维护，与 C++
  `m_AllNickNameSet` / `m_cNickNameMap` 同构。
- 补定向测试，按 `cs` token 回写服务器知识库。

## Capabilities

### New Capabilities
- `user-profile-completion`: 登录创角触发、补全信息校验链与改名/改头像契约。

### Modified Capabilities
无（复用 `ai-robot-identity` 的名字表，不修改其 spec）。

## Impact

- `central-server` / `gate-server`：新增资源与常量类，改
  `UserStatusService` / `ReportGCMsgHandler` / `CentralMessageForwarder` 与相关测试。
- 不涉及 proto 变更；`GSToGC` 已有 `NotifyNewNickname` / `NotifyNewHeaderid` /
  `UserBaseInfo` 消息。
- `PostCSNotice` 的公告体系在 Java 侧无等价实现，按 `移植文档沉淀规则.md` 规则 5
  显式留【待确认】段落，不静默略过。

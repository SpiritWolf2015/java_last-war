# Tasks（登录创角补全链路）

> 用户 2026-12-05 裁定：3 个独立 change、连续做完、不中途打断，可拆多个本地 commit，
> 最后各自归档；仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 全库实测客户端创角触发、`CSUserMgr_GCMsg.cpp` 校验链、改名/改头像、
      敏感词表、错误码、路由缺口与 Java 侧基础设施（见 design 立项实测表）。
- [x] 0.2 用户裁定本轮拆分与 proto 范围。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 创角触发、配置与唯一集

- [x] 1.1 新用户不写占位昵称、`sendLoginSuccess` 下发 DB 原值（空昵称）。
- [x] 1.2 复制 `NamedFilterWorld.ini`，`CsUserCfgManager` 增
      `loadInvalidWordCfg()` / `checkInvalidWorld(String)`；新增 `UserProfileConsts`
      常量类（错误码、长度、改名费用等 C++ 值）。
- [x] 1.3 `StatusRepository` 增 `findAllNicknames()`，
      `UserStatusService.init()` 加载 `allNickNames`，提供 `changeUserNickName` 的
      erase/insert 语义；把 `AiRobotNameCfgManager` / `CsUserCfgManager` 注入
      `UserStatusService` 的显式装配链。

## 2. 补全信息校验链

- [x] 2.1 `handleCompleteUserInfo` 按 C++ 顺序实现六项校验与真实错误码，
      成功后写性别/头像/昵称、维护唯一集、重新下发 `UserBaseInfo`、落库与日志。
- [x] 2.2 `PostCSNotice` 的公告体系留【待确认】段落，不自造实现。

## 3. 改名与改头像

- [x] 3.1 `CentralMessageForwarder` 的 `@GcForward` 加 8286 / 8500；
      `ReportGCMsgHandler` 加两个分支与反序列化委托。
- [x] 3.2 改名实现：长度 <3 / 唯一集冲突 / 20 钻石、扣钻、
      `NotifyNewNickname`、落库、`AskRet`；改头像实现：`NotifyNewHeaderid` 与落库。
- [x] 3.3 在线好友 SNS 列表下行留【待确认】段落。

## 4. 收尾与归档

- [x] 4.1 补定向测试与源码锁；`mvn test`（8 模块）、
      `python scripts/ci/check_all.py` 12 步、`openspec validate --changes` 全绿。
- [x] 4.2 按 `cs` token 派 `doc-syncer` 回写 `docs/cppToJava/servers/central/`，
      主 agent 复核后提交；据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [ ] 4.3 `openspec archive port-login-profile-completion -y` 同步主 spec，
      归档产物本地 commit（不 push）。

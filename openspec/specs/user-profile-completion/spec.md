# user-profile-completion Specification

## Purpose

TBD - created by archiving change port-login-profile-completion. Update Purpose after archive.

## Requirements

### Requirement: 新用户登录 SHALL 触发客户端创角界面

系统 SHALL 不给新用户写占位昵称，`GSToGC.UserBaseInfo` SHALL 下发昵称 DB 原值（空昵称），使客户端 `OnNetMsg_NotifyUserBaseInfo` 广播 `eGameEvent_InputUserData` 进入补充信息界面；SHALL NOT 用 `username` 兜底昵称。

#### Scenario: 创角界面触发

- **WHEN** 新用户首次登录并收到 `UserBaseInfo`
- **THEN** `nickname` SHALL 为空且 `guid > 0`，客户端 SHALL 进入输入角色名字、选性别、选头像与随机名字界面
- **AND THEN** 老用户已有昵称时 SHALL 照常进入大厅，下发字段语义不变

### Requirement: 补全信息 SHALL 按 C++ 校验链处理

系统 SHALL 复刻 `CSUserMgr_GCMsg.cpp:33-108`：昵称非空、长度 ≤32、非法字符、AI 名字表冲突、昵称唯一集冲突、空用户依次判定，错误码 SHALL 使用 C++ `EFBAllErrorCode` 真实值；成功后 SHALL 写性别/头像/昵称、维护唯一集、重新下发 `UserBaseInfo` 并落库。

#### Scenario: 校验与错误码

- **WHEN** `GCToCS.CompleteInfo`（8195）到达 CentralServer
- **THEN** 依次按上述顺序校验并以下发 `AskRet(8195, code)` 结束失败路径，成功路径 SHALL 返回 0
- **AND THEN** 非法字符 SHALL 由 `NamedFilterWorld.ini` 的 27 个子串判定，AI 名字表冲突 SHALL 复用 `AiRobotNameCfgManager.containsAiRobotName`
- **AND THEN** 源码锁 SHALL 以真红验证「回退到 username 兜底或跳过任一校验即失败」

#### Scenario: 昵称唯一集

- **WHEN** 进程启动、补全昵称、改名或加载已有账号
- **THEN** 唯一集 SHALL 与 C++ `m_AllNickNameSet` 同构：启动加载全部账号昵称、改昵称 erase 旧值并 insert 新值、冲突时 SHALL 拒绝
- **AND THEN** 成功后 SHALL 重新下发 `UserBaseInfo` 并落库

### Requirement: 改名与改头像 SHALL 由 CS 完整处理

系统 SHALL 在 Gate 转发白名单与 `ReportGCMsgHandler` 中登记 8286 / 8500；改名 SHALL 判定长度 <3、唯一集冲突与 20 钻石并扣钻，下发 `GSToGC.NotifyNewNickname`；改头像 SHALL 下发 `GSToGC.NotifyNewHeaderid`；两者 SHALL 更新昵称/头像与落库。

#### Scenario: 路由与下行

- **WHEN** 客户端发送 `AskChangeNickName`（8286）或 `AskChangeheaderId`（8500）
- **THEN** Gate SHALL 转发到 CS 且 CS SHALL 只有一个入口处理，成功时 SHALL 下发对应 Notify 消息
- **AND THEN** 失败时 SHALL 下发 `AskRet(askid, code)`，钻石 SHALL NOT 被错误扣除

#### Scenario: 未对齐项显式留档

- **WHEN** 检查 `PostCSNotice` 的公告体系与在线好友 SNS 列表下行
- **THEN** Java 侧无等价实现时 SHALL 在知识库与 design 留【待确认】段落，SHALL NOT 写成已对齐

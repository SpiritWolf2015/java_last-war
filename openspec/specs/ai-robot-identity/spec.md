# ai-robot-identity Specification

## Purpose

TBD - created by archiving change port-ai-robot-name-and-head. Update Purpose after archive.

## Requirements

### Requirement: AI 中文名字表与头像表 SHALL 由进程级配置管理器加载

系统 SHALL 从 classpath 加载 `CSConfig/AiRobotName.txt`（UTF-8 无 BOM、逗号分隔的 2301 个中文名）与 `CSBattleMgr/HeadSelect.xml`（34 条 `Atlas_Num`），去重集 SHALL 用于昵称冲突校验；去重后数量 ≤10 时 SHALL 记录 ERROR 日志；配置缺失 SHALL 导致启动失败。

#### Scenario: 配置加载与去重

- **WHEN** 进程启动显式调用配置管理器 `init()`
- **THEN** 名字表 SHALL 有 2301 项且去重集有 2301 项，头像表 SHALL 有 34 条 `Atlas_Num`
- **AND THEN** 中文字符串 SHALL 正常解码，SHALL NOT 出现整表塌缩成同一串的形态
- **AND THEN** 去重集数量 ≤10 时 SHALL 记录含去重数与总数的 ERROR 日志，配置缺失 SHALL 抛 `IllegalStateException`

### Requirement: AI 身份 SHALL 按 C++ 规则随机分配并同场去重

系统 SHALL 复刻 `CSBattle.cpp:60-100`：头像从头像表随机取（空表为 0），名字从名字表随机取并在同一场战斗内去重最多 32 次，超限追加 `_` 与座位号，空表兜底 `"AI"`；分配结果 SHALL NOT 使用 `"AI-" + 座位号` 形态。

#### Scenario: 随机分配与兜底

- **WHEN** 匹配达成后按 `aiRobots` 生成 AI 身份
- **THEN** 每个座位 SHALL 得到中文名与非 0 头像（配置表非空时），且同场名字 SHALL 不重复
- **AND THEN** 32 次重试仍重复时 SHALL 追加 `_座位号` 后缀，名字表为空时 SHALL 用 `"AI"`、头像表为空时 SHALL 用 0

### Requirement: 座位表与建战请求 SHALL 复用同一份 AI 身份

匹配达成回调内 SHALL 只生成一次 AI 身份映射，`GSToGC.BattleSeatPosInfo` 与 `CSToSS.CreateBattle` SHALL 取同一份结果，客户端座位显示与 SceneServer 建战单位的名字/头像 SHALL 一致。

#### Scenario: 两处下发一致

- **WHEN** 匹配达成并同时下发座位表与建战请求
- **THEN** 同一座位在两处消息里的 `nickname` 与 `headid` SHALL 逐字相同
- **AND THEN** 源码锁 SHALL 以真红验证「重新出现 `AI_ROBOT_NAME_PREFIX` 拼接或 `setHeadid(0)` 写死即失败」

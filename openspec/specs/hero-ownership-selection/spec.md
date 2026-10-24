# hero-ownership-selection Specification

## Purpose
TBD - created by archiving change port-cs-ss-config-and-hero. Update Purpose after archive.
## Requirements
### Requirement: 玩家可选英雄 SHALL 来自拥有英雄与免费英雄

CentralServer 计算玩家可选英雄时 SHALL 合并两部分：玩家已拥有的英雄（对齐 C++ DB 表 gameuser_hero
的 hero_id / hero_end_time / hero_buy_time，过期条目 SHALL 被剔除）与 HeroBuyCfg 中
消耗类型为 eConsumeType_Free 的免费英雄。

#### Scenario: 拥有英雄与免费英雄合并

- **WHEN** 玩家拥有 10001、10002，且 HeroBuyCfg 中 10003 为免费英雄
- **THEN** 可选英雄 SHALL 为 10001、10002、10003

#### Scenario: 已过期英雄被剔除

- **WHEN** 玩家拥有条目 hero_end_time 已早于当前时间且不等于永久标记
- **THEN** 该英雄 SHALL NOT 出现在可选列表中

### Requirement: CreateBattle SHALL 携带 canUseHeroList

CentralServer 下发 CSToSS.CreateBattle(16500) 时 SHALL 为每个真人玩家填充 canUseHeroList 字段，
数据取自上一条的可选英雄集合；AI 补位条目不需要该字段。

#### Scenario: 单人加 AI 场景也携带可选英雄

- **WHEN** 1 名真人加 5 个 AI 补位创建战斗
- **THEN** 真人条目的 canUseHeroList SHALL 非空，AI 条目 SHALL 不带该字段

### Requirement: SS SHALL 使用 canUseHeroList 校验选英雄

SceneServer 收到 AskTrySelectHero(16505) / AskSelectHero(16506) 时 SHALL 校验所选英雄在
canUseHeroList 内且未被同队选中；不在列表内 SHALL 拒绝并回错误码，SHALL NOT 用本地配置兜底放行。

#### Scenario: 选择未拥有英雄被拒绝

- **WHEN** 玩家选择的英雄不在 canUseHeroList 内
- **THEN** SHALL 回 AskRet 错误码，且 SHALL NOT 进入选人完成状态

#### Scenario: 同队重复选择被拒绝

- **WHEN** 同队已有玩家选择了该英雄
- **THEN** SHALL 拒绝本次选择

### Requirement: 可选英雄 SHALL 下发给客户端

进入战斗阶段 SceneServer SHALL 向玩家下发可选英雄列表（对齐 C++ 的 HeroList 下发时机与内容）；
大厅阶段 CentralServer SHALL 下发 NotifyCSHeroList(221)（对齐 SynUser_AllHeroList）。

#### Scenario: 进入战斗后客户端拿到可选英雄

- **WHEN** 玩家完成 EnterBattle 进入选英雄阶段
- **THEN** 下发的英雄列表 SHALL 等于该玩家的 canUseHeroList

### Requirement: dev 环境 SHALL 提供兜底英雄池

当玩家英雄数据为空时，CentralServer SHALL 使用配置项 central.hero.fallback-hero-ids 作为兜底，
默认值为 HeroCfg 中的全量英雄 id（10001–10019、10021、10022、19999）。

#### Scenario: 新账号无英雄数据时仍可联调

- **WHEN** 玩家英雄表为空且配置了兜底池
- **THEN** 可选英雄 SHALL 取兜底池，客户端选英雄界面 SHALL 有内容

### Requirement: 英雄 id 口径 SHALL 与 C++ 一致

战斗内使用的英雄 id SHALL 为 HeroCfg 的 eOT（10001+ 区间），大厅 221 若照搬 C++ 则使用商品 ID
（100001+）并在代码中显式标注口径来源，SHALL NOT 混用两者。

#### Scenario: 不再出现 1001 这类错误 id

- **WHEN** 构造或下发英雄 id
- **THEN** SHALL 来自 HeroCfg / HeroBuyCfg 的真实 id，SHALL NOT 使用 DEFAULT_HERO_POOL 旧常量


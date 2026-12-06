# battle-hero-phase-and-movement Specification

## Purpose

匹配战斗的选英雄阶段与进入战斗后的英雄行为契约：AI SHALL 按随机延时参与选英雄并广播试选/最终选定，AI 英雄类型 SHALL 差异化分配，工厂创建的英雄 SHALL 绑定本场战斗上下文以启用配置驱动行为树与移动输入。

## Requirements

### Requirement: AI 英雄类型 SHALL 差异化

战斗内英雄差异化分配器 SHALL 由启动壳显式注入战斗服务，未指定英雄的座位 SHALL 从机器人英雄池随机取不重复的类型，真人自选英雄 SHALL 优先占坑。

#### Scenario: 分配器装配（A1）

- **WHEN** 启动壳装配战斗服务
- **THEN** `BattleService` SHALL 持有非 null 的分配器，bootstrap 时 SHALL 调用其分配结果
- **AND THEN** 门禁测试 SHALL 以「移除注入」验证真红，AI 英雄全部回退 10001 即失败

### Requirement: 选英雄阶段 SHALL 让 AI 参与并广播选择结果

AI 座位 SHALL NOT 在建战时直接标记为已选英雄；选英雄阶段 SHALL 按随机延时广播试选英雄，达到次数或超时后广播最终英雄并回写类型，全部选定或阶段超时后 SHALL 推进到下一阶段。

#### Scenario: AI 试选与最终选定（B1）

- **WHEN** 战斗处于选英雄阶段且存在 AI 座位
- **THEN** 服务端 SHALL 按各自随机时间点广播 `NotifyTryToChooseHero`，随后广播 `NotifyBattleHeroInfo` 作为最终选定
- **AND THEN** AI 的英雄类型 SHALL 从机器人英雄池去重取，且 SHALL 写回座位信息供出场复用
- **AND THEN** 定向测试 SHALL 以「AI 建战时即标记已选」验证真红

### Requirement: 进入战斗后英雄 SHALL 可移动

战斗进入运行态后，AI 英雄 SHALL 由行为树驱动产生移动输入，真人英雄的移动上行消息 SHALL 能被服务端接收并处理，SHALL NOT 全部停留在出生点。

#### Scenario: 英雄移动链路（C1）

- **WHEN** 战斗进入运行态
- **THEN** 服务端 SHALL 出现 AI 英雄的移动输入，且真人移动消息 SHALL 能被转发进战斗队列
- **AND THEN** 定向测试与运行日志 SHALL 以「移除修复」验证真红

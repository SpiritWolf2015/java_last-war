# Proposal（修复选英雄阶段与战斗移动的三个联调缺口）

## Why

上一轮修复后客户端已能进入战斗场景，但用户联调反馈三个现象。日志实证（`logs/scene-server.log` 11:46:35 那局，1 真人 + 5 AI 补位）：

1. **选择英雄 UI 看不到 AI 选英雄**：C++ `CSSBattle::CheckSelectHeroTimeout`
   （`SSBattle.cpp:206-285`）为每个 AI 生成随机选英雄时间点，到点后
   `RandomPickHero` 并 `BroadMsgToGC_TrySelectHero`（msgId 28），若干次后
   `BroadMsgToGC_SelectHero`（msgId 21），全部选定/超时才 `eSSBS_SelectRune`。
   Java 侧没有这段移植：`BattleMessageService.handleCreateBattle` 直接把 AI/OB
   `bu.setHeroChoosed(true); bu.setLoadComplete(true)` 跳过整个阶段。
2. **真人/AI 英雄都停在出生点不动**：gate 已注册 `AskMoveDir`(16387)/`AskMovePos`(16409)
   转发器，但本次战斗中 `Gate->Scene forwarded` 无一条 `otherMsgId=16387/16409`，
   客户端未发移动指令；
   服务端 AI 英雄（objguid 113–118）也没有任何 `AskMovePos` 上行，
   `AiBehaviorService - AI ... MoveTar` 全是小兵/野怪（145–160）。
3. **AI 队友英雄相同**：日志中 5 个 AI 全为 `Hero_10001`。`BattleHeroTypeAssigner`
   已实现「真人自选优先 + 机器人英雄池去重随机」，且
   `SceneRuntimeConfiguration.battleHeroTypeAssigner(...)` 有工厂方法，但
   `SceneRuntimeBootstrap` 从未调用它，`BattleService.heroTypeAssigner` 恒为 null，
   `resolveAssignedHeroTypeId` 全部回退 `DEFAULT_HERO_TYPE_ID=10001`。

三者同属「选英雄 → 开打」链路：#3 是装配接线缺失，#1 是 C++ 阶段语义未移植，
#2 是 AI 英雄输入与客户端主控下发的联调缺口。

## What Changes

- **批次 A（#3）**：启动壳构造并注入 `BattleHeroTypeAssigner`，让 bootstrap 的英雄
  分配真正走去重池；补源码锁/门禁测试。
- **批次 B（#1）**：移植 C++ `CheckSelectHeroTimeout` 的 AI 选英雄阶段：AI 不再建战时
  直接 `heroChoosed=true`，改为按随机延时广播 `NotifyTryToChooseHero`、
  最终广播 `NotifyBattleHeroInfo`，并与既有阶段 deadline 协调推进。
- **批次 C（#2）**：修 AI 英雄与真人英雄的移动链路，确保进入战斗后英雄能自主/受控移动，
  以运行日志与定向测试验证。
- 不改 proto / 线格式、不改 `ServerConfig.xml`、不改 Unity 客户端（只读参考）。

## Capabilities

### New Capabilities
- `battle-hero-phase-and-movement`：战斗选英雄阶段 SHALL 让 AI 参与并广播选择结果，
  AI 英雄类型 SHALL 差异化，进入战斗后英雄 SHALL 可移动。

## Impact

- 触碰的架构原则/约束：**A2**（改动均由编译期图/显式工厂接线，无 Spring 容器注解、
  无 `getInstance()`）；**A6**（#1 按 C++ `SSBattle.cpp:206-285` 完整复刻语义）；
  **A1 / 线程归属**（新增阶段驱动落在 battle actor 的 tick 阶段，
  SHALL NOT 引入锁 / volatile / 原子类 / 并发容器）；**A10**（一文件一主体、
  无 lambda / 匿名类 / 嵌套类 / switch）；**检查项 19/20**（四层卫生与源文件规模）。
- 改动面：`scene-server` 若干生产类与新增测试类、openspec 产物。
- #1 属 C++ 语义移植（对齐 `SSBattle.cpp:206-285`），按 `移植文档沉淀规则.md`
  SHALL 由 `doc-syncer` 以 token `ss` 回写对应知识库；#2/#3 为 Java 侧联调缺陷。
- 仅本地 commit，SHALL NOT `git push`。

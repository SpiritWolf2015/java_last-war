## Context

Nomal 匹配（EBattleMatchType.Nomal=2）走 MatchRoomNomal。房间创建时建立时间阶梯：
Start=0 秒，Finish=randInt(10,30) 秒，中间 R1~R4 由 rand 逐级减半得到；每档带一个 mustCount
（必定人数，用于下发给客户端的 BattleMatcherCount 显示）。开局条件只有两个：
真人满员（userCount == SeatCount）或当前档 mustCount == SeatCount（即抵达 Finish 档），
随后 buildAiRobots() 用 AI 补足空位并回调 onBattleMatched。

也就是说：单人匹配必然要等到 Finish 档，等待时长 = RandInt(10,30) 秒，且无法从配置调整。
C++ 原件 CMatchList_Nomal.cpp:76 同样是 RandInt(10,30) 硬编码，Java 是忠实移植。

约束：不改动 proto、不改动客户端；默认行为必须与原件一致（10 / 30）。

## Goals / Non-Goals

**Goals:**

- 让「等待多久后必定补 AI 开局」的区间（min/max 秒）可通过配置调整。
- 缺省值 10 / 30，保证不配置时行为与 C++ 原件一致。
- 非法配置（min < 1、max < min）回退默认并记录 warn，不导致启动失败。

**Non-Goals:**

- 不给 MatchListVsAI 增加超时补 AI（C++ 原件 VsAI 是凑满 PlayerModel[0] 才开局，改动属于新功能，
  不在本次范围）。
- 不改 MapLoadCfg.xml 的结构与人数模型语义。
- 不改 BattleMatcherCount 的下发内容与频率。

## Decisions

**决策 1：用 Spring 全局配置（central.match.ai-fill-wait-seconds-min/max），而不是写进 MapLoadCfg.xml。**

方案 B 由用户选定。全局配置只需新增一个 @Component 读取 @Value，并沿
MatchMgr → MatchListNomal → MatchRoomNomal 透传；若改成按地图配置则要扩展 SMapLogicCfg 与 XML 解析，
改动面更大。当前诉求是「联调时全局调快」，全局配置足够。

**决策 2：新增配置类而非塞进 CentralServerConfig。**

CentralServerConfig 已经承载数十个无关字段（服务器、DB、Redis、公会、任务等）。匹配等待是匹配领域概念，
单独一个 MatchAiFillWaitConfig 更内聚，也便于 MatchMgr 直接注入。

**决策 3：透传用「新增可选构造器 + 保留原构造器」。**

MatchMgr 与 MatchListNomal 保留单参构造器（默认 10 / 30），新增带等待区间的构造器；
MatchRoomNomal 保留现有 4 参测试构造器并新增 5 参。这样既有测试（MatchListNomalTest、
MatchmakingServiceIdentityTest）与默认行为都不受影响，Spring 侧用带参构造器注入。

**决策 4：校验放在配置类，回退而非抛异常。**

min < 1 或 max < min 时记录 warn 并用 10 / 30，避免一个笔误让 CentralServer 起不来；
房间内 randInt(min, max) 仍保证 max >= min。

## Risks / Trade-offs

- [风险] 把 min/max 配得过小（如 1 秒）会让真人几乎没机会凑队，正式环境体验变差 →
  **缓解**：缺省 10 / 30 不变，仅由显式配置改变；yml 注释说明语义。
- [风险] 构造器重载增多，容易出现「Spring 注入了带参构造器但列表创建处忘传参」而静默用默认值 →
  **缓解**：透传链路只有三跳，且新增测试断言配置生效（1 / 1 时 1 秒开局）。
- [风险] 全局配置对所有地图生效，无法按地图差异化 → **缓解**：当前无此需求；将来需要时可在
  MatchRoomNomal 内用「地图配置优先、全局配置兜底」扩展，不动接口。

## Migration Plan

1. 新增 MatchAiFillWaitConfig，MatchMgr / MatchListNomal / MatchRoomNomal 透传等待区间。
2. central-server 与 all-in-one 的 yml 增加 central.match.ai-fill-wait-seconds-min/max（默认 10 / 30）。
3. 全量 mvn install -DskipTests，重启。
4. 验证：默认配置行为不变；把 min/max 设为 1 / 2 后，单人开始匹配约 1~2 秒即进入战斗。
5. 回滚：把 yml 配置改回 10 / 30 或删除即可恢复原行为；代码改动在没有配置时等价原实现。

## Open Questions

- 正式环境期望的等待区间是多少？（缺省沿用 10 / 30）
- 后续是否需要给 VsAI 列表也加超时补 AI？（C++ 原件无此逻辑，属于新功能）

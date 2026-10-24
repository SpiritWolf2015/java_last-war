## Context

C++ 原件（只读参考）的配置体系分三层：

1. **CS 加载**：CCSCfgMgr::Initalize（CSCfgMgr.cpp:36）链式调用约 25 个 Load*Cfg，全部用
   boost property_tree 读 conf/CSBattleMgr 下的 XML，逐字段填 C struct，存进内存 map。
   CSUserCfgMgr 另加载 IAPShop 下的 HeroBuyCfg 等，只服务 CS 本地商城与解锁逻辑。
2. **网络下发**：SS 连上 CS 后（AskRegiste 8194 → AskRegisteRet 16386 → OnRealEstablish），
   SSWorkThreadMgr::OnEvent（SSWorkThreadMgr.cpp:262-272）在 IfInitAll 为 false 时发一次
   AskAllCfgList(8199)；CS 的 OnMsgFromSS_AskAllCfgList（CSBattleMgr_SSMsg.cpp:93-118）顺序扇出
   22 条 Notify*CfgList。payload 是 repeated string cfg，每条是 sizeof(struct) 字节的裸内存
   （FillStrOfCfg，CSBattleMgr.cpp:88-92，x86 小端，MSVC 默认 8 字节对齐，因此含 padding，
   且部分 struct 未做 memset，padding 值未定义）。唯一结构化例外是 16426 SSGameFuncSwitch。
3. **SS 落库**：SSCfgMgr.cpp:22-44 注册表，每条 OnMsgFromCS_* 循环 memcpy 回 struct 后 Add*Cfg；
   另有 SS 本地加载（MapObjCfg、Map/*.map、SS_* 地图与引导配置），CS 不感知。

Java 现状：接收端有 19 个 handler 骨架且能小端解析，但
（a）CS 不发送、SS 不请求；
（b）解析字段严重不全（HeroCfg 15 项只落 4 项、NPCCfg 缺 17 项、NewSkillCfg 偏移疑似错位）；
（c）缺 16395 与 16426 两个 handler；
（d）SS 本地地图与引导配置全缺。

英雄链：C++ 权威数据在 CS——GetHeroVec（CSUser.cpp:1102-1117）= DB gameuser_hero 的 heroListMap
加 HeroBuyCfg 中 eConsumeType_Free 的免费英雄；AddBattleHeroAndOtherList（CSBattle.cpp:182-191）
写入 CreateBattle 字段 11 canuseherolist；SS 的 IfCanSelectHero（SSBattle_AskHandler.cpp:17-45）
只认这个列表，无本地兜底。大厅的 SynUser_AllHeroList（221，CSUser.cpp:1188 调用）走另一套口径
（商品 ID 100001+），与战斗内英雄 ID（10001+）不同，移植时须分清。

## Goals / Non-Goals

**Goals:**

- 完整复刻 C++ 配置同步面：CS 加载 → 握手 → 扇出 → SS 落库 → SS 本地补充。
- 覆盖 C++ 原件下发的全部 22 条 Notify*CfgList 与 SS 本地配置。
- 英雄数据回归 C++ 语义：拥有关系 + 免费英雄 → canUseHeroList → 选英雄校验与下发。
- 每条 struct 解析都有显式 offset 的 Codec 与单测。

**Non-Goals:**

- 不改 proto 的 wire 格式（保持 repeated string）；不把 struct 改写成结构化 protobuf。
- 不引入 Lua（网络上的 16397 / 8203 是 C++ 死代码，本地 SSLua 属战斗脚本层，Java 侧已另行实现）。
- 不实现商城购买与支付（IAPShop 的购买流程属 CS 商城业务，本次只取 HeroBuyCfg 的免费判定）。
- 不重做 SS 已有的战斗逻辑，只把配置数据源接通。

## Decisions

**决策 1：wire 保持 repeated string，Java 侧写显式 offset 的 Codec。**

C++ 只有 FillStrOfCfg 一条路径（21 处调用），改结构化等于换协议，而老服已下线无法对拍验证。
Java 侧已有先例（UnitConfigManager.java:827 的小端解析）。Codec 必须显式声明每个字段的 offset 与
类型、显式 skip padding，不得依赖 Java 类字段顺序推导，也不得依赖 padding 字节的值。

**决策 2：配置 XML 作为资源放进各模块 src/main/resources/CSBattleMgr/，用 classpath 加载。**

与现有 MapLogicCfgManager（CFG_PATH 加 getResourceAsStream）保持一致；C++ 用工作目录相对路径，
Java 用 classpath，语义等价且便于打包。CS 需要的表放 central-server，SS 本地表放 scene-server。

**决策 3：扇出顺序与 C++ 一致，且 SS 侧一次性（IfInitAll 语义）。**

对齐 SSWorkThreadMgr.cpp:262-272：只在首次建立 CS 连接后发一次 8199，避免重复灌表。
CS 侧 OnMsgFromSS_AskAllCfgList 的 22 条顺序照抄 C++（NPC → Hero → Shop → Goods → RobotAI →
RobotPath → NewSkill → 10 个 SkillModel → PassitiveSkill → 三种被动效果 → GameLogSwitch）。

**决策 4：eOT 分段规则照搬。**

AddHeroCfg（SSCfgMgr.cpp:302）：eOT 在 [10000,15000) 区间时额外进机器人可选英雄池。其余表以 eOT
为 key，技能模型以 skillModelID 为 key 并写入类型索引，被动以 ID 为 key 写类型索引。

**决策 5：英雄拥有关系先用 DB 表对齐 C++，配置仅作兜底。**

C++ 权威是 DB gameuser_hero（user_id, hero_id, hero_end_time, hero_buy_time）加 Redis 缓存。
Java 侧引入同等表，CS 读取后与 HeroBuyCfg 免费英雄合并；dev 环境若表为空，用配置项
central.hero.fallback-hero-ids 兜底（默认全量 22 个英雄 id），保证联调可用。

## Risks / Trade-offs

- [风险] struct 有 MSVC 8 字节对齐 padding，且部分 struct 未 memset → 解析错位会静默产生错误数值
  → **缓解**：每个 Codec 配一条「用 C++ 真实配置构造的字节样本」单测，断言关键字段；先做
  HeroCfg / NPCCfg / NewSkillCfg 三个最高风险表，并逐字段对拍 C++ 的 sizeof 与 offset。
- [风险] 现有解析偏移疑似错位（SkillConfigManager 的 NewSkillCfg）→ **缓解**：本次以 C++
  FBAll_Const.h 为准重算偏移并补单测，不沿用旧实现。
- [风险] 配置生效后替换硬编码回落，可能改变现有战斗行为 → **缓解**：scene-server 全量测试
  （909 个）必须保持通过；分阶段启用，先灌表再切消费点。
- [风险] 一次性移植面大 → **缓解**：tasks 按「CS 加载 → 握手扇出 → SS 落库 → 本地配置 → 英雄链」
  分五组，每组可独立验证，但目标都是完整实现而非占位。

## Migration Plan

1. CS 侧配置加载器与资源就位（先 HeroCfg / NPCCfg / GoodsCfg / ShopCfg 四张主表）。
2. 打通握手与扇出，跑通 22 条消息端到端（用日志断言条数与条目数）。
3. SS 侧落库：补 handler、补字段、修偏移、补单测。
4. SS 本地地图与引导配置。
5. 英雄链：DB 表 → GetHeroVec 等价 → CreateBattle 填 canUseHeroList → SS 校验与下发 → 大厅 221。
6. 全量测试 + 联调（单人匹配 → 选英雄 → 进战斗）。

## Open Questions

- 玩家英雄数据在 Java 侧落 JPA 实体还是沿用 StatusRepository 的 JDBC 模式？倾向复用现有持久化层。
- 大厅 221 的口径：照搬 C++ 的商品 ID（需 HeroBuyCfg 映射），还是统一成英雄 ID？照搬更忠实，
  但需确认客户端解析口径（Unity 侧 CanChooseHeroList 无填充点，需一并确认）。
- 16391 / 16392（Buff / Skill）、16400 / 16401（Runes）、16402（WildMonster）C++ 也未下发，
  是否随本次补齐？暂按「不下发」与 C++ 对齐。

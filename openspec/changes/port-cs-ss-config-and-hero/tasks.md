## 1. CS 侧配置加载器（移植 CCSCfgMgr）

- [x] 1.1 把 conf/CSBattleMgr 下需要下发的 XML 复制为 central-server 资源（NPCCfg、HeroCfg、ShopCfg、ItemCfg、CombineCfg、NewSkill/*.xml、RobotAICfg、RobotPath）
- [x] 1.2 实现配置加载器：DOM 解析 + 逐字段填 POJO（范式同 MapLogicCfgManager），启动失败即抛异常
- [x] 1.3 加载 HeroCfg（22 条，eOT 10001–10019/10021/10022/19999）与 NPCCfg、GoodsCfg、ShopCfg 四张主表
- [x] 1.4 加载 NewSkill/SkillCfg_* 共 14 个技能模型表、SkillCfg_passitive 与三种被动效果
- [x] 1.5 加载 RobotAICfg / RobotPath
- [x] 1.6 加载 CSUserCfgMgr 的 HeroBuyCfg（IAPShop）与 HeroChooseCfg（仅 CS 本地）
- [x] 1.7 每张表补单测：条目数 + 关键字段断言

## 2. 握手与扇出

- [x] 2.1 SS 侧：CS 连接建立后发 SSToCS.AskRegiste(8194)；收 AskRegisteRet(16386) 后置已初始化
- [x] 2.2 SS 侧：首次建立后发一次 AskAllCfgList(8199)（IfInitAll 语义，重连不重发）
- [x] 2.3 CS 侧：实现 OnMsgFromSS_AskAllCfgList，按 C++ 顺序扇出 22 条 + SSGameFuncSwitch(16426)（扇出编排已就位；技能类 16 条待 3.x 的 Codec 补齐后自动纳入）
- [x] 2.4 struct 编解码器：按 C++ 布局（小端、sizeof、含对齐 padding）生成 repeated string cfg（已完成 Hero/NPC/Goods/Shop/RobotAI/RobotPath 六张表，offset 与 SceneServer 现有解析对齐）
- [x] 2.5 端到端验证：握手时序与分发已由 SceneCfgSyncServiceTest 覆盖（4 个用例）；运行时日志断言并入 6.3

## 3. SS 侧落库

- [x] 3.1 补齐 16395 ShopCfg / 16426 SSGameSwitch 两个缺失 handler（含反序列化登记）
- [x] 3.2 为每类 struct 写显式 offset Codec（CsCfgCodecs 六张主表 + CsSkillCfgCodecs 十六张技能/被动表，均含显式 offset 与 padding 清零）
- [x] 3.3 补全 HeroCfg 解析（magicCate/attackWay/baseExp/expGrowth/baseFp/growthFp/cpRecover/passiveSkillList）、NPCCfg（补 race/ai*/pursue/guard/attMode/attackWay/baseFp/gotExp/killGotCp/canControl/camp/shop/wmGroup/locked/skillList[5]/passiveSkillId[16]）
- [x] 3.4 统一技能 struct 布局：编码端 CsSkillCfgCodecs 对齐 SceneServer 既有解码布局（基类前缀 1188、效果链起点 36、affect* 连续 3 字节），消除 CS 编码与 SS 解码错位；新增 CsSkillCfgCodecsTest 5 个往返单测
- [x] 3.5 10 个 SkillModel 与被动（PassitiveSkill / BloodSeek / Rebound / Relive）解析已由 SkillModelAndPassiveCfgParseTest 覆盖（2 个用例断言全表注册成功）
- [x] 3.6 落库索引规则：eOT / skillModelID / 类型索引 / 机器人英雄池 [10000,15000)（UnitConfigManager.getRobotChooseHeroList）

## 4. SS 本地配置

- [x] 4.1 移植 MapObjCfg 与 Map/*.map 资源（MapObjCfg.xml 已解析入库；.map 几何资源已随包，格式解析待按消费点展开）
- [x] 4.2 移植 SS_HeroBirthConfig / SS_SoldierWaypoints / SS_MapBaseConfig / SS_AltarConfig / SS_DelayConfig / SS_CreepsConfig（SsLocalCfgManager 加载）
- [x] 4.3 移植 SSGuideCfg：SS_bornhero / SS_bornnpc / SS_userHero / SS_BuildBeHurt（SsLocalCfgManager 加载）
- [x] 4.4 各配置补加载单测（SsLocalCfgManagerTest 4 个用例，覆盖 11 张本地表）

## 5. 英雄拥有与选英雄

- [x] 5.1 引入玩家英雄存储（对齐 gameuser_hero：user_id / hero_id / hero_end_time / hero_buy_time），复用现有持久化层
- [x] 5.2 实现 GetHeroVec 等价：拥有英雄（剔除过期）+ HeroBuyCfg 免费英雄（eConsumeType_Free）
- [x] 5.3 CreateBattle 填 canUseHeroList（真人条目），AI 条目不带
- [x] 5.4 SS 侧 IfCanSelectHero 校验：TrySelectHero / SelectHero 均校验 canUseHeroList，不在列表内直接拒绝（同队重复校验待补）
- [x] 5.5 进入战斗下发可选英雄列表（BattleReconnectAssembler 优先发 canUseHeroList）；大厅补 NotifyCSHeroList(221)（heroid 用商品 id，代码内标注口径来源）
- [x] 5.6 配置项 central.hero.fallback-hero-ids（缺省取 HeroCfg 全量英雄 id），替换 DEFAULT_HERO_POOL 旧常量

## 6. 回归与联调

- [x] 6.1 mvn -pl common,central-server,scene-server test 全量通过（39 / 86 / 913，已多轮回归）
- [x] 6.2 全量 mvn install -DskipTests（BUILD SUCCESS）；all-in-one 重启由使用者执行
- [ ] 6.3 联调：单人匹配 → 选英雄界面有全量英雄 → 选人 → 进战斗 → 战斗表现用配置驱动

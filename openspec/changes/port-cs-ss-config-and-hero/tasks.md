## 1. CS 侧配置加载器（移植 CCSCfgMgr）

- [ ] 1.1 把 conf/CSBattleMgr 下需要下发的 XML 复制为 central-server 资源（NPCCfg、HeroCfg、ShopCfg、ItemCfg、CombineCfg、NewSkill/*.xml、RobotAICfg、RobotPath）
- [ ] 1.2 实现配置加载器：DOM 解析 + 逐字段填 POJO（范式同 MapLogicCfgManager），启动失败即抛异常
- [ ] 1.3 加载 HeroCfg（22 条，eOT 10001–10019/10021/10022/19999）与 NPCCfg、GoodsCfg、ShopCfg 四张主表
- [ ] 1.4 加载 NewSkill/SkillCfg_* 共 14 个技能模型表、SkillCfg_passitive 与三种被动效果
- [ ] 1.5 加载 RobotAICfg / RobotPath
- [ ] 1.6 加载 CSUserCfgMgr 的 HeroBuyCfg（IAPShop）与 HeroChooseCfg（仅 CS 本地）
- [ ] 1.7 每张表补单测：条目数 + 关键字段断言

## 2. 握手与扇出

- [ ] 2.1 SS 侧：CS 连接建立后发 SSToCS.AskRegiste(8194)；收 AskRegisteRet(16386) 后置已初始化
- [ ] 2.2 SS 侧：首次建立后发一次 AskAllCfgList(8199)（IfInitAll 语义，重连不重发）
- [ ] 2.3 CS 侧：实现 OnMsgFromSS_AskAllCfgList，按 C++ 顺序扇出 22 条 + SSGameFuncSwitch(16426)
- [ ] 2.4 struct 编码器：按 C++ 布局（小端、sizeof、含对齐 padding）生成 repeated string cfg
- [ ] 2.5 端到端验证：日志断言 22 条消息与各表条目数

## 3. SS 侧落库

- [ ] 3.1 补齐 16395 ShopCfg / 16426 SSGameSwitch 两个缺失 handler
- [ ] 3.2 为每类 struct 写显式 offset Codec（禁止靠字段顺序推导，显式 skip padding）
- [ ] 3.3 补全 HeroCfg 解析（15 项全字段）、NPCCfg（补 17 项）、GoodsCfg
- [ ] 3.4 以 FBAll_Const.h 为准重算并修正 NewSkillCfg 偏移（当前疑似错位），补 bytes 单测
- [ ] 3.5 补全 10 个 SkillModel 与被动（PassitiveSkill / BloodSeek / Rebound / Relive）解析与单测
- [ ] 3.6 落库索引规则：eOT / skillModelID / 类型索引 / 机器人英雄池 [10000,15000)

## 4. SS 本地配置

- [ ] 4.1 移植 MapObjCfg、Map/*.map 与地图静态数据加载
- [ ] 4.2 移植 SS_HeroBirthConfig、SS_SoldierWaypoints、SS_MapBaseConfig、SS_AltarConfig、SS_DelayConfig、SS_CreepsConfig
- [ ] 4.3 移植 SSGuideCfg：SS_bornhero / SS_bornnpc / SS_userHero / SS_BuildBeHurt
- [ ] 4.4 各配置补加载单测

## 5. 英雄拥有与选英雄

- [ ] 5.1 引入玩家英雄存储（对齐 gameuser_hero：user_id / hero_id / hero_end_time / hero_buy_time），复用现有持久化层
- [ ] 5.2 实现 GetHeroVec 等价：拥有英雄（剔除过期）+ HeroBuyCfg 免费英雄（eConsumeType_Free）
- [ ] 5.3 CreateBattle 填 canUseHeroList（真人条目），AI 条目不带
- [ ] 5.4 SS 侧 IfCanSelectHero 校验：必须在 canUseHeroList 内且未被同队选中，否则回错误码
- [ ] 5.5 进入战斗下发可选英雄列表；大厅补 NotifyCSHeroList(221)（标注商品 ID 口径来源）
- [ ] 5.6 配置项 central.hero.fallback-hero-ids（默认全量 22 个英雄 id），替换 DEFAULT_HERO_POOL 旧常量

## 6. 回归与联调

- [ ] 6.1 mvn -pl common,central-server,scene-server test 全量通过
- [ ] 6.2 全量 mvn install -DskipTests 并重启 all-in-one
- [ ] 6.3 联调：单人匹配 → 选英雄界面有全量英雄 → 选人 → 进战斗 → 战斗表现用配置驱动

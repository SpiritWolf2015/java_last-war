## Why

Java 服务器的「配置同步面」目前是空的：SceneServer 侧虽然写了 19 个 Notify*CfgList 的接收 handler，
但 CentralServer 从不发送任何一条，SceneServer 也从不请求——C++ 里那条
「SS 连上 CS → AskAllCfgList(8199) → CS 扇出 22 条配置」的启动握手链在 Java 侧完全缺失。结果是
UnitConfigManager / SkillConfigManager / PassiveSkillConfigManager / RobotAiConfigManager 运行时全表为空，
英雄、NPC、物品、技能模型、被动、机器人 AI 一律回落到硬编码默认值（半径 0.40、吸附不可用、
技能学不了、机器人行为树走硬编码 SelectorNode）。

同一条链上的「英雄」也断着：C++ 由 CS 在 CreateBattle(16500) 的 canUseHeroList 字段下发可选英雄
（数据 = DB gameuser_hero 拥有的英雄 + HeroBuyCfg 里 eConsumeType_Free 的免费英雄），SS 侧
IfCanSelectHero 据此校验。Java 侧既没有 DB 英雄表、没有 HeroBuyCfg、也不填 canUseHeroList，
只有一个口径错误的硬编码常量 DEFAULT_HERO_POOL = [1001,1002,1003,1004]（真实英雄 id 是
10001–10019、10021、10022、19999，见 conf/CSBattleMgr/HeroCfg.xml）。所以客户端选英雄界面为空，
流程卡在进入战斗前。

本次按「完整移植 C++」的目标，把这两块一次性补齐，不做最小闭环。

## What Changes

- **CS 侧配置加载器**：移植 CCSCfgMgr（conf/CSBattleMgr/ 下 NPCCfg、HeroCfg、ShopCfg、
  ItemCfg/CombineCfg、NewSkill/SkillCfg_* 共 14 个技能模型表、SkillCfg_passitive 及三种被动效果、
  RobotAICfg、RobotPath 等），以及 CSUserCfgMgr 中与英雄相关的 HeroBuyCfg / HeroChooseCfg。
- **CS→SS 握手与扇出**：SS 启动发 SSToCS.AskRegiste(8194) → CS 回 AskRegisteRet(16386) →
  SS 发 AskAllCfgList(8199) → CS 按 C++ 顺序扇出 22 条 Notify*CfgList + SSGameFuncSwitch(16426)。
- **wire 层保持 C++ 原样**：repeated string cfg，每条是一个 C++ struct 的裸内存（x86 小端、
  含 MSVC 8 字节对齐 padding）。Java 侧为每类 struct 写显式 offset 的 Codec，不做「改结构化
  protobuf」这类换协议的改动。
- **SS 侧落库**：补齐缺失的 16395 ShopCfg / 16426 SSGameSwitch handler；补全 HeroCfg / NPCCfg /
  GoodsCfg 的字段解析（当前 15 项只落地 4 项）；修正 SkillConfigManager 的偏移错位；补全被动与
  SkillModel 各表；移植 eOT 分段规则（10000–15000 进机器人英雄池）。
- **SS 本地配置**：移植 SSCfgMgrExt 的地图与引导配置（MapObjCfg、Map/*.map、SS_HeroBirthConfig、
  SS_SoldierWaypoints、SS_MapBaseConfig、SS_AltarConfig、SS_DelayConfig、SS_CreepsConfig、
  SSGuideCfg 下的 SS_bornhero / bornnpc / userHero / BuildBeHurt）。
- **英雄拥有与选英雄**：引入玩家英雄数据（对齐 DB gameuser_hero）与 HeroBuyCfg 免费英雄，
  CS 在 CreateBattle 填 canUseHeroList，SS 侧 IfCanSelectHero 校验并下发可选英雄；
  大厅侧补齐 NotifyCSHeroList(221)（对齐 SynUser_AllHeroList）。

## Capabilities

### New Capabilities

- cs-ss-config-sync: CS 加载配置并在 SS 注册后一次性扇出、SS 落库的完整配置同步链路
- hero-ownership-selection: 玩家拥有英雄的数据来源、CreateBattle 可选英雄下发与选英雄校验

### Modified Capabilities

<!-- 无 -->

## Impact

- central-server：新增配置加载层（资源放入 src/main/resources/CSBattleMgr/）、扇出编排、
  玩家英雄数据读取；改动面较大但与其它业务解耦。
- scene-server：新增 AskRegiste / AskAllCfgList 发送、补齐 2 个 handler、补全各 Manager 解析、
  新增 SS 本地配置加载与英雄校验。
- common：不动 proto；新增 struct Codec（放 scene-server，只有 SS 需要解析）。
- 运行时行为：配置下发生效后，单位半径、技能、吸附、物品、机器人 AI 由配置驱动，替换现有硬编码
  回落——需要回归 scene-server 全部战斗测试。

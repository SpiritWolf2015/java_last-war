# cs-ss-config-sync Specification

## Purpose
TBD - created by archiving change port-cs-ss-config-and-hero. Update Purpose after archive.
## Requirements
### Requirement: SS 与 CS 建立连接后 SHALL 请求一次全量配置

SceneServer 在与 CentralServer 完成注册握手后 SHALL 发送 SSToCS.AskAllCfgList(8199)；
CentralServer SHALL 按 C++ 原件的顺序扇出全部 22 条 Notify*CfgList 与 SSGameFuncSwitch(16426)。

#### Scenario: 首次建立连接触发全量下发

- **WHEN** SceneServer 完成 AskRegiste(8194) / AskRegisteRet(16386) 握手
- **THEN** SHALL 发送一次 AskAllCfgList(8199)，且 CS SHALL 依次下发 NPC(16393)、Hero(16394)、
  Shop(16395)、Goods(16396)、RobotAI(16417)、RobotPath(16419)、NewSkill(16404)、
  10 个 SkillModel、PassitiveSkill(16413)、三种被动效果(16414/16415/16416)、GameLogSwitch

#### Scenario: 连接重建后不重复灌表

- **WHEN** SceneServer 已接收过一次全量配置，之后 CS 连接发生重连
- **THEN** SHALL NOT 再次发送 AskAllCfgList，配置表 SHALL 保持已有内容

### Requirement: CS 侧 SHALL 完整加载下发所需的配置资源

CentralServer SHALL 在启动时加载 CSCfgMgr 对应的全部下发表（NPCCfg、HeroCfg、ShopCfg、
ItemCfg/CombineCfg、NewSkill/SkillCfg_* 共 14 个技能模型表、SkillCfg_passitive 与三种被动效果、
RobotAICfg、RobotPath），加载失败 SHALL 启动失败，SHALL NOT 静默兜底。

#### Scenario: 缺失配置资源时启动失败

- **WHEN** HeroCfg.xml 等必需配置缺失或字段非法
- **THEN** SHALL 抛出明确异常中止启动，日志指出具体文件与字段

### Requirement: 配置 payload SHALL 按 C++ struct 小端布局编码与解码

下发的 repeated string cfg 每条 SHALL 是一个 C++ struct 的裸内存（x86 小端，含 MSVC 8 字节对齐
padding）；SceneServer SHALL 用显式 offset 的 Codec 解码，SHALL NOT 依赖 Java 类字段顺序推导，
SHALL NOT 依赖 padding 字节的取值。

#### Scenario: HeroCfg 全字段解析

- **WHEN** 收到 NotifyHeroCfgList(16394)
- **THEN** SHALL 解析 eOT、n64Cost、eMagicCate、eAttackWay、n32BaseExp/ExpGrowth、
  sBaseFP/sGrowthFP（各 20 个属性）、n32CPRecover、n32CollideRadius、技能列表[7]、
  被动技能[3]、cEmitPos/cOnHitPos、买装序列[32]，并写入 UnitConfigManager

#### Scenario: NPCCfg 与 NewSkillCfg 按 C++ offset 对齐

- **WHEN** 收到 NotifyNPCCfgList(16393) 或 NotifyNewSkillCfgList(16404)
- **THEN** SHALL 按 FBAll_Const.h 的字段顺序与 sizeof 解析，关键字段需有单测断言；
  既有实现中偏移错位的部分 SHALL 被修正

### Requirement: SS 侧 SHALL 按 C++ 规则落库与索引

SceneServer 收到配置后 SHALL 按 C++ 的 key 规则入库：NPC/Hero/Goods/Shop 以 eOT 为 key，
技能模型以 skillModelID 为 key 并写入类型索引 map，被动以 ID 为 key 并写入类型索引；
HeroCfg 中 eOT 落在 [10000,15000) 时 SHALL 额外加入机器人可选英雄池。

#### Scenario: 机器人英雄池分段

- **WHEN** 收到 eOT 为 10001 的 HeroCfg
- **THEN** SHALL 同时进入机器人可选英雄池，供 AI 选英雄使用

### Requirement: SS 本地配置 SHALL 独立加载

SceneServer SHALL 加载 C++ SSCfgMgrExt 对应的地图与引导配置（MapObjCfg、Map/*.map、
SS_HeroBirthConfig、SS_SoldierWaypoints、SS_MapBaseConfig、SS_AltarConfig、SS_DelayConfig、
SS_CreepsConfig、SSGuideCfg 下的 bornhero / bornnpc / userHero / BuildBeHurt）。

#### Scenario: 地图与引导配置可用

- **WHEN** SceneServer 启动或加载某地图
- **THEN** 上述配置 SHALL 可被查询，SHALL NOT 依赖 CS 下发


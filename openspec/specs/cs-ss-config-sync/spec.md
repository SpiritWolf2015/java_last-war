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

### Requirement: 配置 payload SHALL 使用 msgpack 自描述编码

22 条 Notify*CfgList 的每条 cfg 元素 SHALL 是共享配置 POJO 经 msgpack（jackson-dataformat-msgpack，
map 模式，带字段名）编码后的字节串；编码 SHALL 由 POJO 字段名决定，SHALL NOT 依赖字段顺序、
结构体 sizeof 或对齐 padding。编解码依赖 SHALL 锁定 org.msgpack:jackson-dataformat-msgpack:0.9.8
与 org.msgpack:msgpack-core:0.9.8（与工程现有 jackson-databind 2.15.3 配套；0.9.9 在 2.15.3 下
反序列化抛 NoSuchMethodError）。

#### Scenario: HeroCfg 全字段往返一致

- **WHEN** CS 侧将一个 HeroCfg POJO（含技能列表[7]、被动技能[3]、cEmitPos/cOnHitPos、买装序列[32]）
  编码后由 SS 侧解码
- **THEN** 解码结果 SHALL 与编码前逐字段相等（含所有数组元素与 float 值），且 float SHALL 保持
  float32 精度

#### Scenario: 字段值全为 0 时的编码

- **WHEN** 某配置条目的多数字段为 0 或未配置
- **THEN** 编码结果 SHALL 小于原定长 struct 大小，且解码后这些字段 SHALL 仍为 0

#### Scenario: 新增字段不破坏既有解码

- **WHEN** CS 侧 POJO 新增一个字段并重新下发
- **THEN** 未升级的 SS SHALL 忽略该未知字段而不报错（ObjectMapper 关闭
  FAIL_ON_UNKNOWN_PROPERTIES），已升级的 SS SHALL 正确读到该字段

### Requirement: CS 与 SS SHALL 共用同一份配置 POJO 与 Codec

配置 POJO（S*Cfg 系列）SHALL 位于 common 模块，Codec SHALL 为 Spring bean 并由使用方注入，
SHALL NOT 存在 getInstance 静态入口；CS 编码与 SS 解码 SHALL 调用同一份 Codec 方法，
SS 侧各配置 Manager SHALL NOT 自行解析字节 offset。

#### Scenario: SS 侧不存在 offset 常量

- **WHEN** 检查 SS 侧配置加载代码
- **THEN** SHALL NOT 出现结构体字节 offset 常量与 ByteBuffer 逐字段读取逻辑，配置字段 SHALL
  通过 Codec 返回的 POJO 属性获取

#### Scenario: Codec 为容器托管单例

- **WHEN** 容器启动完成
- **THEN** CsCfgFanoutService 与各 SS 配置 Manager SHALL 通过注入获得同一个 Codec 实例，
  该实例内部的 ObjectMapper SHALL 复用，SHALL NOT 每次编解码重建

### Requirement: 配置 payload SHALL 携带格式版本标记

每条 cfg 元素的首字节 SHALL 为格式版本前缀（当前 0x01 表示 msgpack map 模式）；
SHALL NOT 为携带该标记而修改 proto 的 repeated string cfg 字段定义与消息 ID。

#### Scenario: 版本前缀写入与校验

- **WHEN** CS 编码任意一条配置
- **THEN** 输出字节串首字节 SHALL 为格式版本值，其余部分为 msgpack 编码内容

#### Scenario: 版本不匹配时拒绝解析

- **WHEN** SS 收到首字节不是当前已知格式的 cfg 元素
- **THEN** SHALL 记录 error 日志（含表名与消息 ID）并跳过该条配置，SHALL NOT 尝试按默认格式
  解析出数值

### Requirement: 配置解码失败 SHALL 显式报错而非产出默认数值

解码单条配置失败（字节损坏、类型不兼容、版本不匹配）时 SHALL 记录 error 日志并跳过该条，
SHALL NOT 用 0 或默认值填充后继续入库；单条失败 SHALL NOT 中断其余配置条目的加载。

#### Scenario: 单条损坏不影响整表

- **WHEN** NotifyNPCCfgList 中某一条字节损坏
- **THEN** SHALL 跳过该条并记录 error，其余 NPC 配置 SHALL 正常入库，加载完成日志 SHALL 体现
  成功与失败条数

#### Scenario: 关键表全表解码失败时启动可被发现

- **WHEN** HeroCfg 或 NPCCfg 全部条目解码失败
- **THEN** SHALL 输出明确 error 日志，使 SS 表现为配置缺失（机器人英雄池为空）而非随机数值，
  排查时 SHALL 能从日志定位到表名与失败原因

### Requirement: 配置下发的编解码 SHALL 以字段名为契约，SHALL NOT 依赖 C++ struct 的字节 offset
配置在 CS 与 SS 之间的编解码 SHALL 基于字段名（共享 POJO / msgpack），SHALL NOT 通过手工计算结构体偏移读写字段。

#### Scenario: 使用共享 POJO 编解码
- **WHEN** 一条表配置从 CentralServer 下发到 SceneServer
- **THEN** 两侧 SHALL 使用同一份共享 POJO 编解码
- **AND** SHALL NOT 依赖 `sizeof` 或字段偏移量

#### Scenario: 偏移错位必须可被测试发现
- **WHEN** 配置的字段布局发生变化或有新增字段
- **THEN** 解码侧 SHALL NOT 静默读成错误字段
- **AND** 字段语义 SHALL 由单测锁定（构造样例字节并断言关键字段取值）

#### Scenario: 不得因为「C++ 是这么排的」回到手工偏移
- **WHEN** 需要新增或修正一个配置字段
- **THEN** SHALL 通过字段名扩展共享 POJO
- **AND** SHALL NOT 重新引入按字节偏移读写配置的实现


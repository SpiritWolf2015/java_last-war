## REMOVED Requirements

### Requirement: 配置 payload SHALL 按 C++ struct 小端布局编码与解码

**Reason**: C++ 老服已下线，wire 两端现在都是 Java，不再需要为兼容 memcpy(&cfg, sizeof(cfg))
保留裸内存布局。该要求导致结构体布局被写成多份手工 offset 常量（CS 侧 CsCfgCodecs /
CsSkillCfgCodecs，SS 侧 UnitConfigManager / SkillConfigManager / RobotAiConfigManager /
PassiveSkillConfigManager / ShopConfigManager 各一份），新增或纠正字段时漏改一处即产生静默的
数值错位；定长 sizeof(struct) 还携带着对齐 padding 与大量 0 值字段。

**Migration**: 改为 msgpack 自描述编码，布局定义由共享 POJO 承载，CS 与 SS 共用
common 模块中的统一 Codec；SS 侧各 Manager 删除手写 offset 解析逻辑。

## ADDED Requirements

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

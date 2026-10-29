## Why

CS→SS 的 22 条配置下发目前靠"手工复刻 C++ struct 内存布局"承载：CS 侧在 CsCfgCodecs /
CsSkillCfgCodecs 里用显式 offset 常量逐字段写 ByteBuffer，SS 侧并没有复用这份 Codec，而是
在 UnitConfigManager、SkillConfigManager、RobotAiConfigManager、PassiveSkillConfigManager、
ShopConfigManager 里各写了一份自己的 offset 常量（parseIntLE(raw, 196)、buf.getInt(68) 等），
两端靠注释"对齐 C++ FBAll_Const.h"保持一致。这带来三个实际问题：

1. 同一结构体的布局定义被复制 5 份以上，新增或纠正一个字段必须同时改多处，漏改一处就是静默的
   数值错位（不报错，只是战斗数值不对）；
2. payload 是定长 sizeof(struct)（HeroCfg 392 字节、NPCCfg 464 字节），含对齐 padding，
   大量 0 值字段也占满 4 字节；
3. C++ 老服已下线，wire 两端现在都是 Java，不再需要为兼容 memcpy(&cfg, sizeof(cfg))
   而保留裸内存布局。

改用 msgpack 后 payload 按字段名自描述，布局定义只有一份（POJO 本身），两端不可能漂移。

## What Changes

- **BREAKING** 22 条 Notify*CfgList 的 payload 由"C++ struct 小端裸内存"改为"msgpack 编码字节串"，
  proto 的 repeated string cfg 字段本身不变（msgpack 字节串照常塞 string），消息 ID 与下发顺序不变。
- 新增 common 模块的统一配置编解码层（MessagePackFactory + ObjectMapper 单例 bean），
  CS 编码与 SS 解码共用同一份 POJO 定义与同一份 Codec，**BREAKING** 删除 SS 侧各 Manager 内部的
  手写 offset 解析逻辑。
- 引入依赖 org.msgpack:jackson-dataformat-msgpack:0.9.8 与 org.msgpack:msgpack-core:0.9.8
  （在 root pom 的 dependencyManagement 中显式锁版本）；工程现有 jackson-databind 由
  Spring Boot 3.2.8 BOM 锁定为 2.15.3，实测 msgpack 0.9.9 在 2.15.3 下反序列化抛
  NoSuchMethodError（MessagePackParser._updateToken），0.9.8 正常，故固定 0.9.8。
- S*Cfg 系列 POJO 的数组字段（如 SHeroCfg#skillList、#emitPos）由 final 改为可变字段，
  不依赖 Jackson 反射写入 final 实例字段这一脆弱行为；float 一律保持 float32，不升 double，
  避免与既有 ×1000 定点数语义不一致。
- 下发消息新增 payload 格式标记（每条 Notify*CfgList 的 cfg 元素首字节为格式版本），
  使灰度期可判定解码方式；CS 与 SS 仍需同版本升级，但误连时能给出明确错误而不是解析出垃圾数值。
- 保留 POJO 字段上的 C++ 对照注释（FBAll_Const.h:2104 等），移植期交叉验证能力不丢失。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- cs-ss-config-sync: payload 编码要求由"C++ struct 小端裸内存 + 显式 offset 解码"改为
  "msgpack 自描述编码 + 单一 Codec 解码"；新增 payload 格式标记与解码失败即报错的要求。

## Impact

- **依赖**：common/pom.xml 新增 2 个 jar；root pom.xml 的 dependencyManagement 锁版本。
- **CS 侧**：centralserver/config/cs/CsCfgCodecs.java（465 行）、CsSkillCfgCodecs.java（719 行）
  编码实现替换；CsCfgFanoutService 下发路径基本不变。
- **SS 侧**：sceneserver/config/UnitConfigManager、SkillConfigManager、ShopConfigManager、
  ai/robot/RobotAiConfigManager、passive/PassiveSkillConfigManager 去掉手写 offset 解析。
- **POJO**：centralserver/config/cs/S*Cfg.java 约 30 个类下沉到 common 模块（因 central-server
  单向依赖 scene-server，SS 无法引用 CS 的类型），并去掉 final 数组字段。
- **CS 侧 XML 加载**：CsCfgManager、CsSkillCfgManager、CfgXml、SkillEventParser 留在 central-server，
  仅随下沉调整 import，加载逻辑不变。
- **测试**：CsCfgCodecsTest、CsSkillCfgCodecsTest 改为 msgpack 往返断言；
  CsCfgFanoutServiceTest、CsCfgManagerTest 同步；SS 侧配置解析相关测试需覆盖新 Codec。
- **运维**：CS/SS 必须同时发版；all-in-one 启动链路不受影响（单进程内两端同版本）。

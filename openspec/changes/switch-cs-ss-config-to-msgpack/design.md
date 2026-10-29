## Context

CS→SS 的 22 条配置下发目前复刻 C++ 的裸内存布局：C++ 原件 CSBattleMgr.cpp:89 的 FillStrOfCfg
直接 memcpy((char*)pCfg->data(), &cfg, sizeof(cfg))，结构体都是 POD（FBAll_Const.h:2104 的
SHeroCfg 等），protobuf 侧只负责承载 repeated string cfg。

Java 移植时把这个布局翻译成两套手工 offset 表：

- CS 编码：centralserver/config/cs/CsCfgCodecs.java（465 行）、CsSkillCfgCodecs.java（719 行），
  每个字段一个 offset 常量，写定长 ByteBuffer（HeroCfg 392B / NPCCfg 464B / GoodsCfg 336B）；
- SS 解码：没有复用上面这份 Codec，而是在 UnitConfigManager（parseIntLE(raw, 196)）、
  SkillConfigManager（buf.getInt(68)）、RobotAiConfigManager、PassiveSkillConfigManager、
  ShopConfigManager 里各写一份自己的 offset 常量，靠注释对齐 C++ 头文件。

关键结构约束：central-server 依赖 scene-server（见 central-server/pom.xml），反向不成立，
因此 CS 与 SS 共享的任何类型只能放在 common 模块。

其它工程约束：JDK 21 + Spring Boot 3.2.8（jackson-databind 被 BOM 锁为 2.15.3）；
进程级单例必须是 Spring bean（禁止 getInstance）；源码注释中文、运行日志英文。

## Goals / Non-Goals

**Goals:**

- payload 按字段名自描述，结构体布局定义在全仓库只有一份（POJO 本身）；
- 删除 SS 侧 5 处手写 offset 解析，CS/SS 共用同一份 Codec；
- 定长 padding 与 0 值字段的浪费消失（实测 HeroCfg：struct 392B → msgpack map 235B）；
- 新增或纠正配置字段时只需改 POJO，不需要同步改多份 offset 常量；
- 端到端可验证：往返测试 + 22 张表扇出测试 + all-in-one 冒烟。

**Non-Goals:**

- 不改 proto 的消息 ID、repeated string cfg 字段与 22 条下发顺序；
- 不引入 protobuf message 方案（即不把 repeated string cfg 改成 repeated HeroCfg cfg）；
- 不改 CS 侧 XML 加载逻辑（CsCfgManager / CsSkillCfgManager / CfgXml 只随 POJO 包名调整 import）；
- 不做配置热更新、增量下发与配置缓存；
- 不动 SS 侧领域对象模型（UnitConfig、SkillConfig、ParsedNpcCfg 等保持现有结构）。

## Decisions

**D1：用 jackson-dataformat-msgpack 映射 POJO，不用 msgpack-core 手写 packer/unpacker。**
msgpack-core 的 MessagePacker 需要逐个 packInt / packArrayHeader，本质是把 offset 表换成
"字段顺序表"，仍然两端各写一份且顺序耦合，没解决根本问题。走 Jackson 后编码规则由 POJO 字段名
决定，CS/SS 引用同一个类即天然一致。
备选方案：msgpack-core 手写（拒绝，等价于重写 offset 表）；protobuf message（本次不做，见 Non-Goals）。

**D2：锁 org.msgpack:jackson-dataformat-msgpack:0.9.8 与 org.msgpack:msgpack-core:0.9.8。**
实测（JDK 21 + 本工程 jackson 2.15.3）：0.9.9 序列化正常但反序列化抛
NoSuchMethodError: MessagePackParser._updateToken，原因是 0.9.9 按 jackson 2.18.2 编译，
而 Spring Boot 3.2.8 的 BOM 把 jackson-databind 强制锁在 2.15.3；0.9.8（编译基线 2.16.1）实测
编解码与 final int[] / float[] 回填均正常。版本在 root pom.xml 的 dependencyManagement 中显式
锁定，实际声明放在 common/pom.xml。不借机升级 jackson，避免扩大影响面。

**D3：S*Cfg POJO 与 Codec 下沉到 common 模块。**
因为 central-server 单向依赖 scene-server，SS 无法引用 CS 的 POJO，共享类型只能落在 common。
XML 加载相关类（CsCfgManager、CsSkillCfgManager、CfgXml、SkillEventParser）留在 central-server，
仅调整 import。

**D4：Codec 做成 Spring bean，不写静态单例。**
ConfigPayloadCodec（@Component）内部持有 new ObjectMapper(new MessagePackFactory())，
对外暴露 encodeHero / decodeHero 等成对方法与通用的 encode(Object) / decode(byte[], Class)。
使用方（CsCfgFanoutService 与 SS 各 Manager）一律注入，禁止 getInstance 静态入口
（遵守仓库"禁止手写进程级单例"规则）。ObjectMapper 必须复用，不在每次编解码时创建。

**D5：payload 首字节为格式版本，proto 不动。**
每条 cfg 元素 = 1 字节版本前缀（当前 0x01 表示 msgpack map 模式）+ msgpack 字节串。
解码端先校验首字节，不匹配时记 error 并跳过该条，而不是把垃圾字节解析成数值。
这样避免为 22 个 proto message 逐个加字段，也让 CS/SS 版本错配时能显式暴露。

**D6：用 map 模式（带字段名），不用 @JsonFormat(shape=ARRAY)。**
实测同构 HeroCfg：struct 392B / msgpack map 235B / msgpack array 103B。array 模式省掉字段名
但重新引入"字段顺序即协议"的耦合，与本次目标（消除顺序耦合）冲突；配置是启动时一次性全量下发，
体积不是瓶颈。若将来确需压缩体积，可按单表切换 array 模式，届时必须有往返测试守住字段顺序。

**D7：数组字段去掉 final，float 保持 float32。**
现有 SHeroCfg#skillList、#emitPos 等为 public final int[] / float[]，Jackson 目前能靠反射写入
非静态 final 字段，但这属于 JDK 可能收紧的脆弱行为，统一改为可变字段。float 不升 double：
配置里 cpRecover（×1000）、emitPos（/1000）是定点数语义，改精度会引入数值偏差。

**D8：按表分批迁移，先 Hero / NPC / Goods 试点。**
新 Codec 与旧 Codec 短期并存，试点 3 张表验证端到端后，再铺开 SkillModel*（10 张）、NewSkill、
Passive（4 张）、RobotAI（2 张）、Shop。

## Risks / Trade-offs

- **[CS 与 SS 必须同版本升级]** → payload 版本前缀让错配显式报错；all-in-one 单进程内两端天然
  一致，本地验证不受影响。
- **[msgpack 无 schema，字段类型漂移（如 int 改 long）不报错]** → 往返测试断言关键字段值；POJO
  字段类型变更列为评审检查项。
- **[失去与 C++ sizeof / offset 的直接对照]** → POJO 字段保留 FBAll_Const.h 行号注释；必要时在
  docs/cppToJava/ 补一份只读的 offset 对照表，不进代码。
- **[POJO 下沉 common 的影响面]** → 约 30 个类 + CS 侧引用点；用 IDE 重构 + 全量编译验证，且把它
  拆成"先下沉（仍走旧编码）"与"再换编码"两步，便于定位回归。
- **[jackson 版本耦合]** → 未来升级 Spring Boot（jackson ≥ 2.17）时需复测 msgpack 0.9.8；
  在 pom 依赖处写明原因，并以 Codec 往返测试作为升级门禁。
- **[反射序列化性能]** → 启动时一次性，几十毫秒级，不是瓶颈，不为此引入注解处理器或模板生成。

## Migration Plan

1. root pom.xml 的 dependencyManagement 锁 msgpack 0.9.8；common/pom.xml 声明依赖；编译验证。
2. S*Cfg POJO 下沉 common，修正 import；此时编码仍是 struct，跑现有测试确认行为不变。
3. common 新增 ConfigPayloadCodec（msgpack 版），与旧 CsCfgCodecs 并存。
4. 试点：Hero / NPC / Goods 三张表改由新 Codec 编解码（CsCfgFanoutService + UnitConfigManager），
   补往返测试与 SS 解析测试。
5. 铺开其余表：SkillConfigManager（NewSkill + 10 个 SkillModel）、PassiveSkillConfigManager
   （PassitiveSkill + 3 种被动效果）、RobotAiConfigManager（RobotAI + RobotPath）、ShopConfigManager。
6. 删除 CsCfgCodecs / CsSkillCfgCodecs 与所有 offset 常量；清理 SS 侧遗留的 offset 注释。
7. 全量 mvn test；all-in-one 冒烟确认 SS 收到配置、机器人能进战斗。

**回滚**：payload 版本前缀即开关（0x00 为旧 struct 分支）；在第 6 步之后再保留旧 Codec 一个版本，
确认线上无回退需求后删除。

## Open Questions

1. POJO 下沉后的包名定名：com.gzc.just.play.last.war.common.config.cs（沿用现有 config.cs）
   还是 common.cfg？倾向前者，改动面最小。
2. 是否需要在 docs/cppToJava/ 保留一份 struct offset 对照文档，供移植期核对 C++ 数值？
3. POJO 字段命名是否借这次下沉统一（现混用 C++ 风格 n32CPRecover 与 Java 风格 cpRecover）？
   若统一，字段名即 wire 契约，需一次性改完并同步测试。
4. 22 张表中是否存在当前 SS 侧完全未消费的表（可延后迁移）？

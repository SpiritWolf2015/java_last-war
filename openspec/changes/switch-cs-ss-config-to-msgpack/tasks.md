## 1. 依赖落地与兼容性确认

- [ ] 1.1 root pom.xml 的 dependencyManagement 增加 org.msgpack:jackson-dataformat-msgpack:0.9.8 与 org.msgpack:msgpack-core:0.9.8，注释写明"0.9.9 按 jackson 2.18 编译，与本工程 jackson 2.15.3 组合会抛 NoSuchMethodError，勿升"
- [ ] 1.2 common/pom.xml 声明上述两个依赖
- [ ] 1.3 确认 common 与 scene-server 均已在依赖树中拿到 jackson-databind 2.15.3（mvn dependency:tree 核对，勿因 msgpack 传递依赖被抬高）
- [ ] 1.4 编译验证：mvn -pl common -am clean compile -DskipTests

## 2. 配置 POJO 下沉 common（此阶段仍走旧 struct 编码）

- [ ] 2.1 新建包 com.gzc.just.play.last.war.common.config.cs，将 central-server/config/cs 下的 S*Cfg 系列 POJO（约 30 个）迁入
- [ ] 2.2 修正 CS 侧引用：CsCfgManager、CsSkillCfgManager、CsCfgCodecs、CsSkillCfgCodecs、CfgXml、SkillEventParser
- [ ] 2.3 数组字段去掉 final（skillList、passitiveSkillList、emitPos、onHitPos、buyItemList 等），保留字段上的 C++ 对照注释（FBAll_Const.h 行号）
- [ ] 2.4 float 字段保持 float 不升 double；不借机重命名字段（字段名即 wire 契约，见 design Open Questions 3）
- [ ] 2.5 回归：mvn -pl central-server test BUILD SUCCESS（编码格式未变，行为应完全一致）

## 3. 新增 msgpack 统一 Codec（common）

- [ ] 3.1 新增 com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec（@Component），内部持有复用的 ObjectMapper(MessagePackFactory)，禁止 getInstance 静态入口
- [ ] 3.2 提供通用 encode(Object) / decode(byte[], Class) 以及 22 张表的成对编解码方法（encodeHero/decodeHero、encodeNpc/decodeNpc 等）
- [ ] 3.3 payload 首字节写格式版本前缀（FORMAT_VERSION_MSGPACK_MAP = 0x01），解码时校验并剥离后再交给 ObjectMapper
- [ ] 3.4 ObjectMapper 关闭 FAIL_ON_UNKNOWN_PROPERTIES，使新增字段不炸未升级端
- [ ] 3.5 单测 ConfigPayloadCodecTest：22 张表逐表往返一致（含数组与 float）、版本前缀断言、未知字段容忍、版本不匹配时抛明确异常
- [ ] 3.6 单测断言 float 往返为 float32 精度（emitPos/onHitPos 等 ×1000、/1000 定点语义不变）

## 4. CS 侧切换编码

- [ ] 4.1 CsCfgFanoutService 注入 ConfigPayloadCodec，替换 CsCfgCodecs / CsSkillCfgCodecs 的调用
- [ ] 4.2 保持 22 条下发的消息 ID、顺序与 repeated string cfg 字段定义不变
- [ ] 4.3 更新 CsCfgFanoutServiceTest：断言 payload 首字节为版本值且可被 Codec 解码
- [ ] 4.4 回归：mvn -pl central-server test BUILD SUCCESS

## 5. SS 侧试点：Hero / NPC / Goods

- [ ] 5.1 UnitConfigManager 注入 ConfigPayloadCodec，删除 parseIntLE / readFightProperty 等 offset 解析与 offset 常量，改为读取解码后的 POJO 字段
- [ ] 5.2 保留现有领域对象映射与落库规则（UnitConfig、ParsedNpcCfg、ParsedGoodsCfg、机器人英雄池 [10000,15000) 分段）
- [ ] 5.3 补 SS 侧解析测试：Hero / NPC / Goods 三表关键字段映射断言（与旧 struct 解析结果逐字段比对）
- [ ] 5.4 回归：mvn -pl scene-server "-Dtest=UnitConfigManager 相关测试" test 通过

## 6. SS 侧铺开其余表

- [ ] 6.1 SkillConfigManager：NewSkill + 10 个 SkillModel 表去掉 offset 解析
- [ ] 6.2 PassiveSkillConfigManager：PassitiveSkill + BloodSeek / Rebound / Relive 去掉 offset 解析
- [ ] 6.3 RobotAiConfigManager：RobotAI + RobotPath 去掉 offset 解析
- [ ] 6.4 ShopConfigManager：Shop 去掉 offset 解析
- [ ] 6.5 每完成一个 Manager 跑一次 mvn -pl scene-server test

## 7. 清理旧实现

- [ ] 7.1 删除 central-server 的 CsCfgCodecs.java 与 CsSkillCfgCodecs.java
- [ ] 7.2 清理 SS 侧各 Manager 遗留的 offset 常量与 offset 注释
- [ ] 7.3 删除或改造 CsCfgCodecsTest / CsSkillCfgCodecsTest（已被 ConfigPayloadCodecTest 取代）
- [ ] 7.4 全量回归：mvn test BUILD SUCCESS

## 8. 端到端验证与文档沉淀

- [ ] 8.1 新增单条 payload 损坏不中断整表加载的测试：损坏条目记 error 并跳过，其余正常入库，完成日志含成功/失败条数
- [ ] 8.2 all-in-one 冒烟：SS 收到全量配置、机器人可选英雄池非空、能进入战斗
- [ ] 8.3 按 .codebuddy/rules/移植文档沉淀规则.md 同步 docs/cppToJava/battle/SceneServerAnalysis（details 补充"payload 由 struct 布局改为 msgpack"、08 对照表、00 索引），必要时在 docs/cppToJava/ 留一份只读的 struct offset 对照表供移植期核对 C++
- [ ] 8.4 openspec validate --changes 通过后归档本 change

# 01-消息与线程模型-CS到SS配置下发 payload 编码（struct 裸内存 → msgpack）

> 2026-10-29 沉淀。对应 openspec change `switch-cs-ss-config-to-msgpack`（已实施完成，尚未归档）。
> 本文只增不覆盖；若后续再次改动 payload 编码，请在文末追加补充段落。

## 1. 背景与范围

CS（central-server）启动后要把 22 条配置表一次性下发给 SS（scene-server），
SS 侧把这些配置装载进 `UnitConfigManager / SkillConfigManager / PassiveSkillConfigManager /
ShopConfigManager / RobotAiConfigManager`。这批消息的共同形态是
`CSToSS.Notify*CfgList`，proto 里只有一个 `repeated string cfg`，
**每个 string 就是「一条配置的字节块」**——字节块内部怎么编码，proto 完全不管。

C++ 老服的做法是把 C++ struct 的裸内存整块 memcpy 进去：

    // c:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:88-93
    template <class Msg, class T>
    void FillStrOfCfg(Msg& pMsg, T& cfg){
        std::string* pCfg = pMsg.add_cfg();
        pCfg->resize(sizeof(cfg));
        memcpy((char*)pCfg->data(), &cfg, sizeof(cfg));
    }

（`memcpy` 在 `CSBattleMgr.cpp:92`；既有 details 文档写的 `:87-91` 偏了一行，以本行为准。）

Java 移植版最初忠实复刻了这个形态：CS 侧用 `ByteBuffer + ByteOrder.LITTLE_ENDIAN`
按手工 offset 逐字段写，SS 侧各 Manager 再各写一份 offset 常量逐字段读，
两端靠注释「对齐 FBAll_Const.h」保持一致。本轮把这条链路改成
**msgpack 编码 + 共享 POJO + 1 字节格式版本前缀**。

**本文覆盖**：payload 编码形态的演进、主链、格式版本语义、依赖版本约束、
以及切换带来的行为变化。

**本文不覆盖**：
- 22 条消息各自的业务装载规则（见 `08-Java迁移代码对照表.md` §12 与各 Manager）；
- 逐字段的 C++ offset 表（另见 `docs/cppToJava/battle/cs-ss-config-struct-offset-reference.md`）；
- 单条消息损坏时的容错装载（见 `ConfigPayloadDecodeFailureTest`）。

## 2. 结论摘要

1. C++ 的 CS→SS 配置下发**不是 protobuf 字段序列化**，而是 `sizeof(struct)` 的裸内存 memcpy
   （`CSBattleMgr.cpp:88-93`），proto 只负责搬运 `repeated string cfg`。
2. Java 侧原本把这份裸内存布局抄了两遍（CS 编 / SS 解），
   **同一结构体的布局定义被复制 5 份以上**，漏改一处就是静默的数值错位（不报错，只是战斗数值不对）。
   2026-10-27「所有技能点不动且零日志」与 2026-10-28 `SSkillModelBufCfg` 偏移错误，都是这个根因。
3. 本轮改为 **1 字节格式版本（0x01 = msgpack map）+ msgpack 字节串**，
   CS 编码与 SS 解码共用 `ConfigPayloadCodec` 和同一份 POJO，布局定义在仓库里只有一份。
4. **proto / 消息 ID / 下发顺序全部未变**（`git diff d3f9a790 HEAD -- common/src/main/proto/` 为空），
   改变的只是 `cfg` 字符串内部的字节布局。
5. 实测体积（SHeroCfg 同构数据）：struct 定长 **392B** → msgpack map **235B** → msgpack array **103B**。
   本次选 **map 模式**（带字段名），牺牲体积换取「字段名自描述、不耦合字段顺序」。
6. 依赖必须锁 `org.msgpack:jackson-dataformat-msgpack:0.9.8`：
   0.9.9 按 jackson 2.18 编译，与本工程 jackson-databind 2.15.3 组合会在反序列化时抛
   `NoSuchMethodError: MessagePackParser._updateToken`（已实测）。**将来升级 jackson 必须重新实测。**
7. 切换带来 3 处行为变化（`bIsCanMove/bIsCanBreak`、`ifHasStartEffect`、`rangeType`），
   其中前两处**没有 C++ 运行日志实证**，已留【待确认】段落（第 8 节）。

## 3. 关键类与职责

| 类 | 模块 | 职责 |
|---|---|---|
| `ConfigPayloadCodec` | common | 唯一编解码入口。`encode(Object)` / `decode(byte[], Class)`；写/校验 1 字节格式版本前缀；持有复用的 `ObjectMapper(MessagePackFactory)` |
| `ConfigPayloadFormatException` | common | payload 为空 / 版本不匹配 / 反序列化失败时抛，带目标类型名 |
| `S*Cfg` 系列 POJO（25 个） | common | 唯一的配置布局定义来源；字段名即 wire 契约。数组字段已去掉 `final`（不依赖 Jackson 反射写 final 实例字段） |
| `CsCfgFanoutService` | central-server | 按 C++ 顺序扇出 22 条消息；全部 encode 调用点已改为 `codec.encode(...)` |
| `UnitConfigManager` | scene-server | Hero / NPC / Goods 装载，改为读 POJO 字段 |
| `SkillConfigManager` | scene-server | NewSkill + 10 张 SkillModel 表，改为读 POJO 字段 |
| `PassiveSkillConfigManager` | scene-server | 被动技能 + BloodSeek / Rebound / Relive，改为读 POJO 字段 |
| `ShopConfigManager` / `RobotAiConfigManager` | scene-server | Shop / RobotAI / RobotPath，改为读 POJO 字段 |
| ~~`CsCfgCodecs` / `CsSkillCfgCodecs`~~ | central-server | **已删除**（commit `3baca2ea`，约 1184 行 struct 裸内存编解码器） |

SS 侧消息入口：`scene-server/.../config/SceneServerDeserializerConfig.java` 注册
`Notify*CfgList` → 各 `Notify*CfgListHandler`（如 `NotifyNewSkillCfgListHandler`），
handler 内部再调 `ConfigPayloadCodec.decode` 并交给对应 Manager。

## 4. 核心函数与调用链

### 4.1 C++ 原件主链（已下线的老服行为，仅作语义基准）

    CCSCfgMgr 里的 std::map<INT32, SCfg>
      -> CCSBattleMgr::PostMsgToSS_Notify*CfgList(ICSSSInfo*)        CSBattleMgr.cpp:96 起
        -> 逐个 FillStrOfCfg(sMsg, iterCfg->second)                  CSBattleMgr.cpp:100/112/125/138...
             resize(sizeof(cfg)) + memcpy(&cfg, sizeof(cfg))         CSBattleMgr.cpp:91-92
      -> GetCSKernelInstance()->PostMsgToSS(piSSInfo, sMsg, sMsg.msgid())
    SS 侧：OnMsgFromCS_Notify*CfgList -> memcpy 回读到同一个 struct（见
           details/05-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md，SSCfgMgr.cpp:1116）

### 4.2 Java 主链（本轮改造后）

    [CS] CsCfgFanoutService#fanoutAll(ctx)
       -> sendNpcCfg / sendHeroCfg / sendShopCfg / sendGoodsCfg
          / sendRobotAICfg / sendRobotAIPathCfg / sendNewSkillCfg
          / sendSkillModelCfgs(Account->Leading->Emit->Range->Buf->Summon->Move->Switch->Purification->Link)
          / sendPassitiveCfgs(PassitiveSkill, BloodSeek, Rebound, Relive)
          / sendGameLogSwitch(NotifySSGameSwitch)
             每一条：codec.encode(cfg)  ->  [0x01][msgpack bytes]
       -> sendCfgList(ctx, msgId, payloads, name)   // repeated string cfg 塞 proto，msgId 与顺序不变

    [SS] Notify*CfgListHandler
       -> ConfigPayloadCodec#decode(payload, SCfg.class)
             payload[0] != 0x01 -> throw ConfigPayloadFormatException（版本错配显式报错）
             Arrays.copyOfRange(payload,1,len) -> objectMapper.readValue(body, type)
       -> UnitConfigManager / SkillConfigManager / PassiveSkillConfigManager
          / ShopConfigManager / RobotAiConfigManager 做 POJO 字段 -> 领域对象映射

### 4.3 22 条消息的构成

`CsCfgFanoutService` 里 `eMsgToSSFromCS_Notify*CfgList_VALUE` 去重后共 **21 条**，
外加 1 条 `eMsgToSSFromCS_NotifySSGameSwitch`（日志开关，非 cfg 表），合计 22 条下发消息。
`codec.encode` 调用点 19 处（3 种被动效果 `BloodSeek/Rebound/Relive` 共用一个循环）。

顺序（`CsCfgFanoutService#fanoutAll`）：
NPC → Hero → Shop → Goods → RobotAI → RobotPath → NewSkill →
Account → Leading → Emit → Range → Buf → Summon → Move → Switch → Purification → Link →
PassitiveSkill → BloodSeek → Rebound → Relive → GameSwitch。

## 5. 算法语义 / 技术细节

### 5.1 payload 结构

    payload[0]     = 1 字节格式版本（0x01 = msgpack map 模式）
    payload[1..]   = msgpack 字节串（ObjectMapper(MessagePackFactory) 的输出）

- 版本前缀的目的：**让两端版本错配显式暴露**，而不是把字节解析成错误数值。
  旧 struct 布局下版本错配的表现是「数值全错但不报错」——这正是 2026-10-27 事故的形式。
- 加前缀而不是改 proto：避免为 22 条 `Notify*CfgList` 逐个改 `.proto` 定义。

### 5.2 map 模式 vs array 模式

msgpack 的 Java 绑定有两种序列化 POJO 的方式：

| 模式 | 特征 | 实测体积（SHeroCfg 同构数据） |
|---|---|---|
| struct 裸内存（旧） | 定长 `sizeof`，含对齐 padding，大量 0 值字段也占满 4 字节 | **392 B** |
| msgpack map（本次选用） | 带字段名的自描述 map | **235 B** |
| msgpack array | 按字段顺序的位置编码 | **103 B** |

选 map 而非 array 的原因：**array 模式把字段顺序变成 wire 契约**，
新增/插入字段即造成静默错位，等于把 struct offset 的老问题换了个形式留下来。
map 模式下字段名即契约，新增字段时未升级端还能靠
`FAIL_ON_UNKNOWN_PROPERTIES = false` 直接忽略。

### 5.3 ObjectMapper 配置

- `MessagePackFactory`（msgpack 的 Jackson `JsonFactory` 实现），复用单个 `ObjectMapper`；
- 关闭 `DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES`——新增字段不应炸掉尚未升级的解码端；
- `float` 一律保持 `float`，不升 `double`，避免与既有「×1000 / ÷1000 定点数」语义不一致；
- 数组字段去掉 `final`，不依赖 Jackson 反射写入 final 实例字段这一脆弱行为。

### 5.4 依赖版本约束（重要）

- `org.msgpack:jackson-dataformat-msgpack` 与 `org.msgpack:msgpack-core` 均锁 **0.9.8**
  （root `pom.xml` 的 `dependencyManagement` 显式锁版本，`common/pom.xml` 声明）。
- **0.9.9 不可用**：它按 jackson **2.18** 编译；本工程 jackson-databind 由 Spring Boot 3.2.8 BOM
  锁在 **2.15.3**。0.9.9 + 2.15.3 组合在反序列化时抛
  `NoSuchMethodError: MessagePackParser._updateToken`（已实测）。
- **将来把 jackson 升到 2.17+ 时必须重新实测** msgpack 版本，不能只升 jackson。

### 5.5 POJO 下沉 common 的动因

`central-server` 单向依赖 `scene-server`，SS 无法引用 CS 的类型。
要让两端共用同一份布局定义，POJO 必须放在 `common`。
本轮 25 个 `S*Cfg` POJO 从 `central-server/.../config/cs/` 下沉到
`common/src/main/java/com/gzc/just/play/last/war/common/config/cs/`。
XML 加载逻辑（`CsCfgManager` / `CsSkillCfgManager` / `CfgXml` / `SkillEventParser`）
仍留在 central-server，仅随下沉调整 import。

## 6. 为什么这样设计

1. **消除「同一份布局被复制 5 份」**：旧的形态下 CS 编一份、SS 各 Manager 各一份，
   靠注释对齐。人是会漏改的，而且漏改不报错。共享 POJO + 单一 Codec 让布局定义在仓库里只有一份，
   **两端不可能漂移**。
2. **C++ 老服已下线，wire 两端现在都是 Java**：不再需要为兼容
   `memcpy(&cfg, sizeof(cfg))` 保留裸内存布局。这是最根本的前提变化。
3. **定长布局的体积浪费**：`SShopCfg` 6148 字节里绝大多数是 0；
   `SSkillModelBufCfg` 4968 字节同理。msgpack map 直接砍掉一半以上。
4. **版本前缀而不是协议版本号**：改 proto 要动 22 个 message 定义，成本高且容易漏；
   1 字节前缀是最小侵入方案，且失败时抛明确异常（`ConfigPayloadFormatException`）而不是解析出垃圾数值。
5. **保留 POJO 上的 C++ 对照注释**：移植期的交叉验证能力不能因为换编码格式而丢失，
   这也是另建 `cs-ss-config-struct-offset-reference.md` 的原因。

## 7. 优点 / 局限 / 坑点

**优点**
- 布局定义单一来源，新增/纠正字段只改一处；
- 版本错配显式报错，不再静默错位；
- 体积显著下降；字段名自描述，抓包即可读；
- 解码失败可逐条跳过（`ConfigPayloadDecodeFailureTest` 覆盖损坏条目不中断整表加载）。

**局限**
- **BREAKING**：CS 与 SS 必须同版本发版，灰度期无法混跑（版本前缀只保证「报错」而不是「兼容」）；
- msgpack map 比 array 大一倍多，如果对带宽极端敏感可后续再切 array（但会重新引入字段顺序耦合）；
- 依赖版本被 jackson 版本反向锁死（0.9.8），jackson 升级要连带重测。

**坑点**
- `BOOLEAN` 是 1 字节，`enum` 是 4 字节，`INT64` 8 字节对齐——这些规则在旧 offset 表里踩过坑
  （`SSkillModelBufCfg.n32FlyEffectID` 名字带 `n32` 但类型是 `BOOLEAN`）。
  切到 msgpack 后不再需要手工算 offset，但**读 C++ 原件核对数值时仍然要遵守这些规则**。
- 旧的 CS 侧编码器漏写了两个 base 字段（`bIsCanMove`/`bIsCanBreak`）和一个被动字段
  （`eRangeType`），说明**「编码器写全了」这件事从来没有被校验过**。
  跨进程二进制协议必须两侧同时断言。

## 8. 【待确认】

以下三处属于「旧 struct 链路与 C++ / msgpack 语义不一致」，切换后行为会变。
原因均已实测确认，但**都没有 C++ 端运行日志实证「哪个行为才是线上正确行为」**，
因此保留为待确认，不写成确定结论。完整 offset 背景见
`docs/cppToJava/battle/cs-ss-config-struct-offset-reference.md` §6。

1. **`SSkillEffectlBaseCfg.bIsCanMove` / `bIsCanBreak`（base offset 19 / 20）**
   - 旧 CS 侧 `CsSkillCfgCodecs.putBase/readBase` 未写未读这两个字节 ⇒ struct 链路上恒为 false；
   - C++ 构造函数默认 `bIsCanMove(TRUE)` / `bIsCanBreak(TRUE)`（`FBAll_Const.h:2320-2321`），
     Java POJO `SSkillModelBaseCfg` 也默认 `true`；
   - 改走 POJO 后取 XML/默认值，**可能为 true**。
   - **待确认**：会影响 `Skill.tryCancelForMove` / `SkillManager.tryPrepareForMove` 的移动打断判定；
     「引导类技能释放中能否移动 / 能否被打断」的判定可能翻转，需联调实证。
   - 代码落点：`SkillConfigManager.java:1021-1024`（已标【待确认】）。

2. **`SPassiveSkillCfg.ifHasStartEffect`（C++ offset 3828）**
   - C++ memcpy 会真实带上；旧的 **SS 侧** offset 解析没读它（CS 侧编码器写了），SS 侧此前恒为 false；
   - 本次按 C++ `SSPassiveSkilllCfg` 补齐映射（`PassiveSkillConfigManager.java:216`）。
   - **待确认**：该字段供 `CSSPassiveSkill::OnAdd` 的 `ChildSightObject` 判定使用，
     无 C++ 运行日志实证，补齐后被动挂载是否多挂一个视野子对象待联调。

3. **`SPassiveSkillCfg.rangeType`（C++ offset 28，`eRangeType`）**
   - 旧 CS 侧编码器跳过 offset 28 ⇒ payload 里恒为 0；改走 msgpack 后真实携带；
   - SS 侧 `PassiveSkillConfigManager` **目前仍未读它**。
   - **待确认**：C++ 是否在某处按 `eRangeType`（0 通用 / 1 近战 / 2 远程）过滤被动触发，
     本次未检索到使用点。属「Java 侧从未实现」，是否补实现待定（不在本 change 范围内）。

4. **既有文档的既有【待确认】仍未关闭**（沿用自 §12.1，本次未处理）：
   `bIsInstant` 不存在、暂借 `bIfImpact`（`SkillConfigManager.java:404-406`）。

## 9. Java 迁移提示

- **不要再手写 offset**：新增/修改配置字段时改 POJO 即可，CS 与 SS 自动一致。
  若发现某处仍在 `buf.getInt(固定数字)`，是遗留，应迁入 Codec。
- **字段名即 wire 契约**：不要借机重命名 POJO 字段；重命名等于改协议。
- **float 不要升 double**：既有 `×1000 / ÷1000` 定点语义依赖 float32 精度。
- **升级 jackson 前先重测 msgpack**：这是本项目里唯一一处被 jackson 版本反向锁死的依赖。
- **联调顺序建议**：先跑 all-in-one 冒烟确认全量配置到达、机器人可选英雄池非空、能进战斗，
  再针对第 8 节三处【待确认】逐项验证。
- **核对 C++ 数值时**用 `docs/cppToJava/battle/cs-ss-config-struct-offset-reference.md`，
  那份表是只读的，不参与编解码；冲突时以 C++ 原件 + POJO 为准。

## 10. 源码定位

| 关注点 | 位置 |
|---|---|
| C++ 原件（struct memcpy） | `c:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:88-93`（memcpy @:92） |
| C++ 结构体定义 | `c:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h`（见 offset 对照表） |
| 唯一编解码器 | `common/src/main/java/com/gzc/just/play/last/war/common/config/cs/ConfigPayloadCodec.java` |
| 解码失败异常 | `common/src/main/java/com/gzc/just/play/last/war/common/config/cs/ConfigPayloadFormatException.java` |
| 共享 POJO | `common/src/main/java/com/gzc/just/play/last/war/common/config/cs/`（25 个 `S*Cfg`） |
| CS 扇出 | `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/CsCfgFanoutService.java`（`fanoutAll` @:62 起） |
| 消息 ID / proto | `common/src/main/proto/CSToSS.proto:17-45`、`:244+`（本轮未改动） |
| SS 解码入口 | `scene-server/.../config/SceneServerDeserializerConfig.java` + `handler/Notify*CfgListHandler.java` |
| SS 装载 | `UnitConfigManager` / `SkillConfigManager` / `PassiveSkillConfigManager` / `ShopConfigManager` / `ai/robot/RobotAiConfigManager` |
| 已删除的旧编码器（git 考古） | `git show d3f9a790:central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/CsCfgCodecs.java` / `CsSkillCfgCodecs.java` |
| 偏移表（只读参考） | `docs/cppToJava/battle/cs-ss-config-struct-offset-reference.md` |
| 关联 details | `details/05-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md`（struct 时代的偏移考古与两次事故根因） |
| 归属 change | `openspec/changes/switch-cs-ss-config-to-msgpack/` |

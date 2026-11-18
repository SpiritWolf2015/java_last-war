## Context

三批共用一个活动 change（对齐用户「大型改动分批、change 保持活动到全部批次完成才归档」节奏）。
实测结论是本 design 的全部依据：

- `UserNetInfo.isValid()` = `gateServerId>0 && gameClientNetId>0`，3 处调用全在 service/controller：
  `BattleService.java:661`、`:1279`、`BattleMessageOutbound.java:43`、
  `EnhancedBattleSessionManager.java:277`、`:330`（共 5 处，全为 `netInfo == null || !netInfo.isValid()`
  形态）。`toString()` 全库无测试断言。
- 语言规则全库基线（1049 个 .java）：中文**日志 0 处**；中文**异常消息 6 处**（全在测试代码）；
  英文说明性注释粗判 146 处，严格启发式后 **4 处** `default no-op` + 1 处 wire 布局注释
  （`MapFileNavMapLoader.java:25` 的 `[int32 mapId][...]`，属规则第 4 节「proto/二进制原始片段」例外）。
  146 处里绝大多数是中文 Javadoc 里合法夹杂的英文技术标识符、C++ 行号引用、`{@code}`、`<li>`、
  配置项、公式——正是规则第 4 节那一长串例外。
- 战斗层并发 API 全库命中 22 个文件，**全部属于** `BATTLE_THREAD_OWNERSHIP_AUDIT.md §10.3`
  「保留清单」（进程级注册表 / config 配置表 / 框架 command 通道 / ID 序列 / static 全局 / 单例服务），
  无一个 per-battle / per-unit 运行态容器——§10.2 已把它们收敛为普通集合。

## Goals / Non-Goals

- Goals：① 一个可复用的 POJO 销项示范；② 语言规则双向 CI 门禁且上线即全绿；
  ③ 零锁规则成文 + CI 门禁且上线即全绿；三批各自独立回归、独立 commit。
- Non-Goals：不批量 Lombok 化其余 35 个类；不新增 Lombok 依赖；不改动 §10.3 任何并发实现；
  不新增 RTT/全局结构；不 push。

## Decisions

### 决策 1（批次 1）：`isValid` 落 `battle/service/UserNetInfoService` 静态方法

`isValid` 是对 `UserNetInfo` 两个字段的纯判定，无状态、无依赖，最合适的是 service 层静态工具方法：

- 新建 `UserNetInfoService implements InBattleService`（满足 4.1「战斗内类恰好一个层次契约」），
  `public static boolean isValid(UserNetInfo info)`，含 `info == null` 兜底。
- 5 处调用点从 `netInfo == null || !netInfo.isValid()` 改为 `!UserNetInfoService.isValid(netInfo)`，
  **不改任何调用方的方法签名、不动 DI 装配图**（静态方法无需注入；`battle.manager` /
  `battle.processor` 两包各补一行 import，`battle.service` 同包可见），
  把改动面压到最小。controller→service 单向依赖成立。
- `UserNetInfo` 加 `@Getter`/`@ToString`（Lombok 已在该模块用过：`gameobject.base.Position` 是 `@Data`），
  删除 2 个 getter / `toString` / `isValid`，源码只留字段 + 构造器 + 注解 → 零手写方法。
  `@ToString` 生成格式与手写略有差异，但全库无断言依赖，安全。
- 销项 = 从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 删掉该 FQN；`pojoClassesHoldNoHandwrittenMethods`
  会因未登记类零手写方法而继续通过，`knownPojoHandwrittenClassesAreStillImpure`（stale 校验）
  也不会把它当遗留。新增 `userNetInfoShallBeCleanAndUnregistered` 语义锁定测试。

### 决策 2（批次 2）：语言扫描器「零误报判据 + 规则第 4 节逐条例外」

脚本 `check_language.py` 双向检查，判据刻意**保守**以做到上线即全绿、且不放过真违规：

- **方向 A（规则 2，日志/输出英文）**：扫描 `LOGGER|logger|log|System.out|System.err` 的
  `trace/debug/info/warn/error/print*` 调用，以及 `throw new|new ...Exception/Error(` 的
  **首个字符串字面量**；含 CJK（`[\u4e00-\u9fff]`）即违规。基线 6 处中文异常消息全部改英文
  （`assert`/`orElseThrow` 的说明文字，属「抛给排查者的异常消息」，规则 2 明确覆盖）。
- **方向 B（规则 1，注释中文）**：逐行提取 `//`、`/* */`、Javadoc `*` 的注释文本；
  含 CJK → 合规；命中「例外/技术特征」→ 跳过；剩余「≥3 个英文单词 + 含空格」→ 违规。
  例外集逐条对应规则第 4 节：URL/主机名/文件路径/配置键（`://`、`C:/`、`.cpp:`、`.h:`、
  `.java:`、`.proto`、`.xml`、`.yml`、`${...}`）、代码标识符与注解/Javadoc 标签
  （`@param|return|...`、`{@code}`、`{@link}`、`::`、反引号、`<li>`/`<p>`、Java 关键字）、
  C++/proto 原始片段与行号（`eMsg*`、`n32*`、`SSBattle`、`CSSBattle`、二进制布局 `[int32 ...]`）、
  第三方 license 头、`TODO/FIXME/NOTE`、`// ignore`、`// fall through`、`CHECKSTYLE`、
  `SuppressWarnings`。`default no-op` **不列例外**——它是说明性英文，按用户「双向严格并修存量」
  改成中文 `// 默认空实现`（4 处）。
- **范围**：8 个模块的 `src/main/java` + `src/test/java` 下 `.java`（规则第 1 节适用范围），
  排除 `target/`、`generated-sources/`（规则第 4 节生成产物例外）。
- 脚本支持 `--root`（与 `check_encoding.py` 一致），违规打印清单 + 退出码 1；全绿退出 0。
  接入 `check_all.py` 作为 `[1/6]` 之后的独立步骤，`sys.executable` 调用，跨平台。

**为什么不写「含空格的连续英文句子」那种更严的判据**：实测 146 处粗判里几乎全是中文注释
合法夹英文技术词，强判据必然大量误报、逼团队加 `CHECKSTYLE:OFF` 绕过，反而破坏门禁公信力。
保守判据 + 规则第 4 节逐条例外 = 可长期维护。

### 决策 3（批次 3）：零锁规则「默认禁止 + §10.3 文件级白名单 + stale 销项」

- **成文规则** `.codebuddy/rules/战斗内线程安全与零额外加锁规则.md`，明确四件事：
  1. **依据**：C++ N+1 线程模型（每战斗固定归属一个 actor 线程），battle 逻辑层零锁、零并发容器
     （`01-C++消息与线程模型.md §6`、`BATTLE_THREAD_OWNERSHIP_AUDIT.md §10`）。
  2. **违规 API 清单**：`synchronized`、`volatile`、`ReentrantLock`/`ReadWriteLock`/`.lock()`/
     `.unlock()`、`Atomic*`、`ConcurrentHashMap`/`ConcurrentLinkedQueue`/`CopyOnWriteArrayList`/
     `newKeySet()`、`CountDownLatch`/`Semaphore`/`CyclicBarrier`/`StampedLock`。
  3. **包范围**：`scene-server/.../sceneserver/battle/` 下除 `manager/` 外的业务子包
     （world/system/model/service/combat/effect/move/target/space/...）+ `gameobject/` 等
     per-battle / per-unit 运行态所在包；排除框架层与进程级边界。
  4. **白名单**：逐文件列出 §10.3 保留清单里落在扫描范围内的 7 个文件，每个注明跨线程理由：
     `battle/manager/{BattleActorRuntime,BattleInbox,BattleRuntimeContext,BattleSessionRegistry,
     BattleThreadContext,UserNetRegistry}`、`battle/system/SightSystem`（5 个 AtomicLong 均为
     ID 序列，§10.3「ID 序列单列说明」明确在缺口 2 收口前保留）。
     `config/`、`ai/robot/`、`connection/`、`gs/`、`damage/`、`passive/` 下的配置表 / 单例 /
     static 全局**不在战斗逻辑层包范围**，天然不扫。
  5. **纪律**：新增违规必须走 command 通道收口，**不得**用恢复并发容器替代（§10.4）；
     白名单文件若不再含违规 API，SHALL 销项（stale 校验），防止白名单变成永久后门。
- **脚本** `check_battle_no_lock.py`：扫描范围内 `.java`，命中违规 API 且文件不在白名单 → 违规；
  白名单中已无违规 API 的文件 → stale 违规。支持 `--root`，退出码 1/0，接入 `check_all.py`。
- 这样「可判定」= 违规 API 清单可枚举、包范围可枚举、白名单可枚举且有 stale 校验，
  且实测上线即全绿（22 个现存文件全在白名单或范围外）。

### 决策 4：三批共享 change、各自 commit、最后归档

对齐用户既定节奏。每批：改文件 → 定向回归 + 真红验证 → 回填 tasks 证据 → 单独本地 commit。
全部完成后跑全量 `mvn test` + `check_all.py`（6 步）+ `openspec validate`，
派 doc-syncer（token `ss`）追加交叉引用，勾齐 tasks，校验，归档，同步主 spec，最终 commit。

## Architecture Principles Compliance（openspec/config.yaml design rules）

| 项 | 是否触及 | 说明 |
|---|---|---|
| SRP | 是 | `isValid` 从 POJO 迁到专责 service，POJO 只留数据 |
| OCP | 否 | 无扩展点变更 |
| LSP | 否 | 无继承变化 |
| DIP | 是 | controller 依赖 service 抽象；静态纯判定不引入实现耦合 |
| ISP | 否 | `InBattleService` 仍为空标记接口 |
| LoD | 是 | 调用点只与 service 单向交互 |
| CARP | 否 | 无组合关系变化 |
| A1 线程边界 | 触及（批次 3） | 规则把「零锁」边界写死，不改 `BattleSession` |
| A2 单例 DI 图 | 否 | `UserNetInfoService` 静态无状态，非进程级单例，无 `getInstance()` |
| A3 VirtualExecutors | 否 | 不新建线程 |
| A4 Nacos | 否 | — |
| A5 路由唯一归属 | 否 | — |
| A6 完整复刻 C++ | 是（批次 3） | 把 §10 的 C++ 零锁语义硬化为规则，非新移植、非死代码 |
| A7 GUID | 否 | — |
| A8 协议/序列化 | 否 | — |
| A9 外部源码只读 | 是 | 依据文档引用绝对路径，不写 C++ 目录 |
| 4.1 战斗内四层 | 是 | `UserNetInfoService implements InBattleService`，恰好一个契约，单向 |
| 4.2 进程级/TCP 四层 | 否 | 不触及 |
| 3 编码/行尾 | 是 | 新增脚本 UTF-8 无 BOM、纯 LF；改既有 Java 保持原行尾 |

## Risks / Mitigations

- **语言扫描器误报**：保守判据 + 全库基线实测（严格判据后仅 4+1 处）+ 修存量 + 真红验证
  （植入中文日志与英文注释，脚本必须 FAIL）。
- **零锁白名单后门化**：stale 校验 + 规则文档明确「新增违规走 command 通道，不得扩白名单」。
- **`@ToString` 行为差异**：全库 grep 确认无断言/日志依赖该字符串。
- **Linux runner 未实测**：与上一轮一致，本机 Windows，`check_all.py` 用 `sys.executable`/`os.pathsep`
  跨平台处理；首次 GitHub Actions 仍需观察（已登记既有待办）。

## 与既有 spec 的分工（收尾实测发现的命名重叠）

`openspec/specs/` 已有三个同主题 spec：`java-comment-language`、`log-message-language`
（规则 1/2 的**规则层**：代码与注释 SHALL 写成什么样，来自
`normalize-java-comments-to-chinese` / `normalize-log-messages-to-english` 两个归档 change）、
`battle-thread-ownership`（**归属层**：battle 状态 SHALL 有唯一 owner 线程、SHALL NOT
施加并发控制，来自 `audit-battle-thread-ownership`）。

本轮三个 capability 描述的是**执行层**：规则如何被 CI 自动拦截、白名单如何可判定、stale
如何销项——这是不同的可观察行为（退出码 / 违规清单 / 白名单集合），不与既有 spec 重复，也
不修改它们。为避免命名混淆，归档同步主 spec 时 SHALL 在新 capability 的 Purpose 里显式
交叉引用上述三个既有 spec，声明「规则层/归属层 vs 执行层」的分工。

- `comment-and-log-language`（新）→ 对应规则层 `java-comment-language` + `log-message-language`
- `battle-thread-safety`（新）→ 对应归属层 `battle-thread-ownership` + 审计 `§10.3` 白名单
- `battle-pojo-anemia`（既有，MODIFIED 追加）→ 销项纪律的落点补充

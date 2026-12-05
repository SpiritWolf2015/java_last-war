# Design（2026-12-05 · AI 中文名字与随机头像）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| C++ 名字表 | `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSConfig/AiRobotName.txt`，22132 字节、GB2312、逗号分隔 2301 项且全部唯一；`CSCfgMgr.cpp:2450-2481` 用 `CChineseCode::GB2312ToUTF_8` 转码后 `boost::algorithm::split` 成 `m_cAiRobotNameMap`，去重成 `m_cAiRobotNameMapForCheck`；去重后 ≤10 打 ERROR |
| C++ 头像表 | `conf/CSBattleMgr/HeadSelect.xml` 34 条 `<info>`，`CSCfgMgr.cpp:454-461` 取 `Atlas_Num` 入 `m_cHeroHeadMap`；`GetHeroHeadMap()` 返回 `vector<UINT32>` |
| C++ 随机分配 | `CSBattle.cpp:60-100`：`srand(time(NULL))`；`aiRobot.guid = ++startguid`（static `1<<48`）、`seat`、`grpid`；`headid = headMap.empty() ? 0 : headMap[RandInt(0, size-1)]`；名字从 `aiNameMap` 随机，`hadRandNames` 去重最多 32 次，超限追加 `_%u`（座位号）；空表兜底 `"AI"`；`level = RandInt(level_min, level_max+1)` |
| C++ 复用点 | `CSUserMgr_GCMsg.cpp:59-64` 创角昵称用 `GetAiRobotNameMapForCheck()` 判冲突（`eEC_NickNameCollision`） |
| Java 现状 | `MatchmakingService.buildBattleSeatPosInfo` 与 `sendCreateBattleToScene` 都用 `AI_ROBOT_NAME_PREFIX + ai.getKey()`、`setHeadid(0)`；`CentralMatchConsts.AI_ROBOT_NAME_PREFIX = "AI-"`；resources 无 `AiRobotName.txt` / `HeadSelect.xml` |
| 下发一致性 | `GSToGC.BattleSeatPosInfo`（客户端座位显示）与 `CSToSS.CreateBattle`（SS 建战单位）必须共用同一次随机结果，否则客户端名字与战斗内单位不一致 |
| 装配形态 | `MapLogicCfgManager implements ProcessDao`，启动壳 `CentralRuntimeBootstrap` 显式 `new` + `init()`，再经 `MatchmakingService.configure(...)` 注入；`MatchmakingService` 由 `CentralServiceConfiguration` 显式工厂构造、进 `CentralProcessSingletonSeed` |
| 知识库 | `移植文档沉淀规则.md`：token `cs` → `docs/cppToJava/servers/central/` |

## 决策

### D1 · 配置资源与加载器

- `central-server/src/main/resources/CSConfig/AiRobotName.txt` 存 UTF-8 无 BOM（C++ 原件
  GB2312 → 转码，逗号分隔形态逐字保留，2301 项不变）。项目编码规则要求 UTF-8 无 BOM，
  因此 SHALL NOT 直接复制 GB2312 字节。
- `central-server/src/main/resources/CSBattleMgr/HeadSelect.xml` 原样复制（本身 UTF-8）。
- 新增 `AiRobotNameCfgManager implements ProcessDao`（与 `MapLogicCfgManager` 同构），
  `init()` 加载两份配置；持有 `List<String> aiRobotNames`、`Set<String> aiRobotNameCheck`、
  `List<Integer> heroHeadIds`；加载失败即抛 `IllegalStateException`（对齐项目「配置缺失即启动失败」）。
  去重集 ≤10 时按 C++ 打 ERROR 日志（含去重数与总数）。
- 不引入手写 `getInstance()`；由启动壳显式构造并注入 `MatchmakingService.configure(...)`。

### D2 · 随机分配服务

新增 `AiRobotIdentityService implements ProcessService`（或承载者形态，按四层契约判定），
方法 `assign(Map<Integer, Integer> aiRobots)` 返回 `Map<Integer, AiRobotIdentity>`，其中
`AiRobotIdentity` 是 Lombok POJO（`nickname` / `headId`）。语义逐字复刻 `CSBattle.cpp:60-100`：
- 头像：`heroHeadIds` 空则 0，否则随机取一个；
- 名字：`aiRobotNames` 空则 `"AI"`，否则最多 32 次随机取未被本场使用过的名字，
  超限追加 `_` + 座位号；
- 用 `java.util.Random`（`RandInt` 等价），不额外加锁、不用并发容器；
  进程级随机源由该服务实例自己持有。

### D3 · 一次性生成、两处复用

`MatchmakingService` 在匹配达成回调（`onBattleMatched`）或 `createBattle` 入口内调用
`assign(aiRobots)` 一次，把结果作为实参传给 `buildBattleSeatPosInfo` 与
`sendCreateBattleToScene`，两处都不再自行拼名字。与 C++ `CCSBattle` 构造期一次生成、
`Start()` 复用同一份 `m_AIRobots` 的语义一致。
`CentralMatchConsts.AI_ROBOT_NAME_PREFIX` 若再无调用点即删除。

### D4 · 线程与作用域

CS 匹配态由全局 actor 串行访问，`assign` 在 `onBattleMatched` 回调内同步执行，
不引入锁 / volatile / Atomic* / 并发容器；新服务属进程级、由显式装配持有。

### D5 · 测试与知识库

补配置加载测试（2301 项唯一、头像 34 条、空表兜底）、去重与 32 次重试测试、
座位表与 CreateBattle 名字/头像一致测试；`mvn -pl central-server test` + 全量 `mvn test`
+ `python scripts/ci/check_all.py` 12 步 + `openspec validate --changes` 全绿。
tasks 勾齐后按 `cs` token 派 `doc-syncer` 回写知识库再归档。

## Risks / Trade-offs

- **[编码]** C++ GB2312 → Java UTF-8，文件字节不同但解码后字符串逐字一致；
  需在测试里断言中文名数量与去重数，防止转码失败导致所有名字塌缩成同一串
  （C++ 注释里明确记录过这个故障）。
- **[随机源]** C++ 每场 `srand(time(NULL))`，Java 用实例级 `Random`；分布语义等价，
  不追求逐场可复现。
- **[配置路径]** C++ `./CSConfig/` 与 `./CSBattleMgr/`，Java 用 classpath 同构路径，
  与既有 `MapLogicCfgManager` 一致。

## 架构原则对照

- SRP / A1：配置加载、随机分配、匹配下发分离。
- DIP / A2：进程级单例由显式装配（编译期图）持有，无 `getInstance()`。
- A10：一文件一主体、无 lambda / 方法引用 / 匿名类 / 嵌套类型 / switch。
- 线程归属：process 作用域单 actor，零额外加锁。

## Migration Plan

1. 资源与配置加载器 → 2. 随机服务 → 3. `MatchmakingService` 两处下发改接同一份 →
4. 测试、知识库、12 步门禁 → 5. 归档同步主 spec。仅本地 commit，不 push。

## 实施复核（2026-12-05 · 连续执行后）

### 实测与方案订正

| 项 | 实施结果 |
|---|---|
| 配置资源 | `CSConfig/AiRobotName.txt` 由 GB2312 转 UTF-8 无 BOM（12216 字符 → 32048 字节），2301 项、去重 2301；`CSBattleMgr/HeadSelect.xml` 原样复制（UTF-8 + CRLF，34 条 `Atlas_Num`） |
| 新增类 | `AiRobotNameCfgConsts`（J1 常量类）、`AiRobotNameCfgManager implements ProcessDao`（`init()` 加载两表、`containsAiRobotName` 供后续创角 change）、`AiRobotIdentity implements ProcessPojo`、`AiRobotIdentityService implements ProcessService` |
| 一次生成、两处复用 | `MatchmakingService.createBattle` 一次 `assign` 后传给 `sendCreateBattleToScene` 与 `buildBattleSeatPosInfo`；`GuideBattleCreationService` 引导战入口同样一次 `assign` 后传给它的两处下发（C++ `CCSBattle` 构造对全部战斗类型生效，立项时未单列） |
| 装配 | `CentralRuntimeBootstrap` 显式 `new AiRobotNameCfgManager()` → `init()` → `new AiRobotIdentityService(...)` → 两个服务的 `configure(...)` 新增参数；`CentralServiceConfiguration` / `CentralProcessSingletonSeed` 形态不变 |
| 常量销项 | `CentralMatchConsts.AI_ROBOT_NAME_PREFIX` 的两处写死拼接用法与常量本体一并删除；`AiRobotIdentityServiceTest` 以源码锁字符串做真红验证 |
| 头像下发 | `CSToSS.CreateBattleUserInfo` 无 headid 字段，头像只经 `GSToGC.BattleSeatPosInfo` 下发，与 C++ `CSBattle.cpp:145-156` 一致；spec 中「两处下发的名字/头像 SHALL 一致」按此口径收敛为名字一致、头像由座位表下发 |

### 验证

- `mvn -pl central-server test`、`mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步
  `ALL CHECKS PASSED`、`openspec validate --changes` 全绿。
- 定向测试：`AiRobotNameCfgManagerTest`（2301/34 数量、中文解码、`containsAiRobotName`）、
  `AiRobotIdentityServiceTest`（名字表内、同场唯一、头像表内、空表兜底、32 次重试后缀、源码锁）、
  `MatchmakingServiceBattleSeatPosInfoTest`（演进到中文名断言并补 nickname 两处一致）、
  `GuideBattleCreationServiceTest` / `MatchmakingServiceCreateBattleTest` 装配同步。
- 按 `cs` token 派 `doc-syncer` 回写 `docs/cppToJava/servers/central/details/04-*.md` 与索引；
  主 agent 复核后删除残留常量并订正文档里已过时的「常量本体仍在」结论。

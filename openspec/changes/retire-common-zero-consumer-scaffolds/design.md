# Design

## Context

承接已归档 change `audit-common-share-dead-beans` 的 C 簇 FQN 复核待裁定点。当前
（HEAD `085a83b3`）`common.inventory.InventoryManager` / `common.quest.QuestManager` 是
`@Component` 自造脚手架，被 `AllInOneImportConfiguration` 按类 `@Import`（第 123/124 行，
共 66 项）以 FQN bean 名实例化（启动日志各 =1），并在 `AllInOneImportCoverageTest` 的
`BATCH_1D1`（第 53/54 行）与 `assertEquals(66, ...)` 登记。scene-server 独立部署的
`@ComponentScan` 还扫 `common` 包，构成第二条注册路径。C 簇已实证这两类与 central-server
侧同名类 FQN 不同、零导错包。

## Goals / Non-Goals

- Goals：四维实证确认「自成 bean 图、零外部消费者、C++ 无对应语义」后清理 2 类；连带收敛
  `@Import` 清单与 coverage 门禁；全量回归 + 启动实证证明无悬空依赖
- Non-Goals：不动 central-server 侧同名类、不动 `CacheManager`（B 簇永久例外）、不动
  scene-server 的 `@ComponentScan` 配置、不动任何共享装配链、不动 C++ 与 Unity、不执行归档
  （change 保持活动）、不 push

## Decisions

### 决策 1：判据是「四维实证 + 运行时实例化」而非「零静态引用」

按 A 簇既定判据与 A6（不抄死代码），SHALL NOT 凭零 FQN import 直接删。本次实证：

| 维度 | `common.inventory.InventoryManager` | `common.quest.QuestManager` |
|---|---|---|
| 形态 | `@Component`（193 行，内部类 `Item`） | `@Component`（182 行，内部类 `Quest`/`QuestTemplate`） |
| FQN import 全库 | 0 | 0 |
| 专属方法调用点 | `getPlayerInventory`/`addItem`/`removeItem`/`useItem`/`hasItem` = 0 | `getPlayerQuests`/`addQuest`/`completeQuest`/`abandonQuest` = 0 |
| 同包其它文件 / 测试 | 无 / 无 | 无 / 无 |
| 运行时实例化 | FQN bean 名 =1 | FQN bean 名 =1 |
| 注册 | `@Import` 清单 123 行 + coverage 53 行 | `@Import` 清单 124 行 + coverage 54 行 |

`getName`/`getId`/`getStatus` 等命中是内部类通用方法名、属其它类调用，非这两类消费者。
两包内仅自身一个文件，无同包引用、无跨模块同包引用。`common/src/test` 无对应测试。
C++ 全库无对应移植语义（Java/Spring 通用管理器脚手架），按移植文档沉淀规则第 1 节不触发
SceneServerAnalysis 回写。

### 决策 2：两条注册路径一并收敛，但不改扫描配置

- all-in-one：由 `@Import` 清单按类注册，删除 SHALL 连带移除清单项与 coverage 断言
- scene-server 独立部署：`@ComponentScan(basePackages={sceneserver, common})` 会扫到这两个
  `@Component`；删类后自然不再注册，SHALL NOT 为清理去改 `excludeFilters`（那是为
  `RedisGateTokenService` / `common.share.*` 设的，与本次无关，改了反而扩大面）
- 其余独立模块 `@SpringBootApplication` 不扫 `common` 包，无影响

### 决策 3：连带改动精确到 4 处 + 删 2 文件

1. `git rm` 两个 `.java`
2. `AllInOneImportConfiguration.java`：移除 `:123/:124` 两项（66 → 64），保持 CRLF
3. `AllInOneImportCoverageTest.java`：`BATCH_1D1` 移除 `:53/:54` 两项（数组 26 → 24 项）、
   `assertEquals(66, ...)` → 64；两处 `@DisplayName` 里的「29 个补齐类 / 共 78 项」是
   1d-2 时的历史硬编码、与当前项数早已不符，按「改代码同步改注释」改为按数组表述
   （「BATCH_1D1 全部登记类」「BATCH_1D1 登记类」），SHALL NOT 换一个新的硬编码数字
   继续过时，保持 CRLF
4. `batchClassesShallKeepStereotypes()` 遍历 `BATCH_1D1` 做 `Class.forName`，若不移除对应
   FQN 会在删类后抛 `ClassNotFoundException` → 必须同步移除

`all-in-one/pom.xml` 的 surefire 硬编码 `skipTests=true`（已知），coverage 门禁只作编译期 /
文档约束，SHALL NOT 声称「门禁跑绿」；64 项断言随全量 `mvn clean test` 的 testCompile 编译通过。

### 决策 4：纯删除无行为变更，无语义锁测试

删的是零消费者自造脚手架，无外部可观察行为变化可按 config.yaml 的 B 规则验红。按 A 簇
子批一/二/三与本 change spec 的既定做法，改由「删类后启动无 BeanCreationException / 共享链
仍注册 / 被删类日志零残留」的启动实证 + 全量回归承载（C 规则：命令 / exit / 用例数 / commit）。

## Risks / Trade-offs

- 启动实证基于 all-in-one + dev-all-in-one profile 的一次启动；独立部署的 scene-server
  未单独启动，其「删类后不再注册」由静态扫描范围推导，SHALL 在 tasks 里如实标注为
  「未单独启动验证」而非声称覆盖
- `InventoryManager.Item` / `QuestManager.Quest` 是内部类，无全库 FQN 引用，删除无悬空
- `getStatus`/`setStatus` 等短名命中已逐项核为其它类型，SHALL NOT 误判为消费者

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查表 1-16 逐项：

1. SRP：删除零职责的自造脚手架，未给存活类加职责 → 合规
2. OCP：不涉及扩展点 → 不适用
3. LSP：不涉及继承 → 不适用
4. DIP：不改依赖方向 → 不适用
5. ISP：不涉及接口 → 不适用
6. LoD：不涉及交互 → 不适用
7. CARP：不涉及复用 → 不适用
8. A1（BattleSession 边界）：不涉及 → 不适用
9. A2（进程级单例由图持有）：被删的是靠 Spring `@Import`/扫描注册、非编译期图持有的
   脚手架 bean，删除正是收敛「壳持有非图业务 bean」→ 合规
10. 三套四层契约：两类均不实现 `InBattle*` / `Process*` / `TcpSession*`，删除不影响门禁 → 不涉及
11. A3（VirtualExecutors）：两类不持有执行器、不起虚拟线程 → 不涉及
12. A4（Nacos）：不涉及 → 不适用
13. A5（路由唯一归属）：不涉及 → 不适用
14. A6（完整复刻 C++ / 不抄死代码）：先做四维实证再删自造、无 C++ 对应的脚手架，
    SHALL NOT 凭零引用删 → 核心约束
15. A8（线格式）：不涉及 → 不适用
16. A9（外部源码只读）：仅只读 Grep C++ → 合规

新增类落点：本轮零新增类；仅新增 openspec change 文档与验证证据。

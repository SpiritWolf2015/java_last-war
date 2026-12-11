# Java 代码格式规范（长期执行）

> 说明：本文件位于项目 `.codebuddy/rules/`，**随项目 Git 分发**。
> 在任何机器上 `git pull` 后都会自动加载，用于统一工程内 Java 源码的排版与命名风格。

## 1. 目标与适用范围

- **目标**：让 `java_last-war` 的 1555 个 Java 源文件（src/main 1246 + src/test 309，2026-11-25 实测）在排版与命名上收敛到同一套风格，
  使 code review 只关注业务逻辑，不再讨论「空行几行」「logger 大写还是小写」这类机械问题。
- **适用范围**：`common / scene-server / gate-server / login-server / central-server /
  balance-server / robot-client / all-in-one` 中所有 `.java` 源文件，
  含 `src/main` 与 `src/test`。
- **不适用**：`target/`、`generated-sources/` 下的生成产物；
  只读的外部源码 `cpp_lastwar`（GBK）、`unity_lastwar`（UTF-16）；第三方库源码。
- **与其它规则的分工**：本文件只管**排版与命名**。
  注释/日志的**语言**由 `Java注释与日志语言规则.md` 管（注释中文、日志英文）；
  文件的**编码与换行**由 `源码与配置文件编码规则.md` 管（UTF-8 无 BOM、LF）；
  两者与本文件冲突时，**语义与编码规则优先**，本文件负责其排版表现。

## 2. 规则（强制）

### 2.1 文件级

**规则 1**：文件 SHALL 以 **UTF-8 无 BOM** 保存，SHALL 以 **LF** 作为行分隔符提交到仓库
（`core.autocrlf=true` 时工作副本显示为 CRLF 属正常，`git diff` 不应出现行尾变更）。
**规则 2**：文件末尾**必须有且只有一个换行**，SHALL NOT 在末尾留空行。
**规则 3**：任何行 SHALL NOT 有**行尾空白**（trailing whitespace）。
**规则 4**：SHALL NOT 使用制表符（TAB）缩进，一律用空格。
**规则 5**：SHALL NOT 出现连续两个以上的空行；SHALL NOT 在文件开头留空行。

### 2.2 排版

**规则 6**：缩进 **4 空格**；续行（wrapped line）相对首行再缩进 **4 空格**。
（对比：Google Style 用 2 空格；本项目存量 860/863 文件已是 4 空格，保持现状。）
**规则 7**：行宽上限 **120** 字符。超限必须换行，断在**运算符之前**、`, `之后、`.` 之前
（方法链换行时 `.` 置于新行行首）。
（对比：阿里 / Spring / Netty 均为 120；现状 98.5% 的行已在 100 以内，合规成本极低。）
**规则 8**：大括号采用 **K&R 风格**：左括号不换行，`} else {`、`} catch {`、`} finally {` 同行。
**规则 9**：空格用法——关键字（`if` / `for` / `while` / `switch` / `catch`）后 SHALL 有空格；
二元/三元运算符两侧 SHALL 有空格；`, `与`;` 后 SHALL 有空格、其前 SHALL NOT 有空格；
方法名与 `(` 之间 SHALL NOT 有空格；`(` 内侧与 `)` 前 SHALL NOT 有多余空格；
强制类型转换后 SHALL 有空格（`(int) value`）；泛型 `Map<String, Integer>` 逗号后 SHALL 有空格。
**规则 10**：数组声明 SHALL 用 Java 风格 `String[] args`，SHALL NOT 用 C 风格 `String args[]`。
**规则 11**：单行 SHALL NOT 写多条语句；`if` / `for` / `while` 的**循环体即使只有一句也 SHALL 带大括号**
（对比：阿里手册允许单行省略，本项目一律要求大括号——防御后续插入语句时漏加括号）。
**规则 12**：`switch` SHALL 带 `default` 分支；有意贯穿（fall through）SHALL 写 `// fall through` 注释。

### 2.3 import

**规则 13**：SHALL NOT 使用通配符 import（`import java.util.*;`）。
**规则 14**：SHALL NOT 存在未使用的 import。
**规则 15**：import SHALL 按三组顺序排列，组内按 ASCII 升序，**组间空一行**：

```
1. java / javax
2. 第三方（org.springframework、io.netty、com.alibaba 等）
3. 本工程 com.gzc.just.play.last.war
```

静态 import 单独一组置于所有常规 import 之后。
（对比：Google Style 用单块 ASCII 排序不分组；本项目按主流 IDE 默认与阿里手册分组。）

### 2.4 命名

**规则 16**：包名全小写、单词直接相连（`com.gzc.just.play.last.war.sceneserver.battle`），
SHALL NOT 用下划线。
**规则 17**：类名 / 接口名 / 枚举名 / 注解名用 **UpperCamelCase**；
方法名 / 变量名 / 参数名用 **lowerCamelCase**；类型参数用单个大写字母（`T` / `E` / `K` / `V`），
必要时以 `T` 结尾（`RequestT`）。
**规则 18**：常量（`static final` 且类型为基本类型或 `String`，值不可变）用 **UPPER_SNAKE_CASE**
（`MAX_MESSAGES_PER_TICK`、`TICK_INTERVAL_MS`）。
**规则 19**：**日志字段一律命名为 `LOGGER`**：

```java
private static final Logger LOGGER = LoggerFactory.getLogger(BattleSession.class);
```

> **这里是本项目对 Google Style 的显式偏离，需全体成员知晓。**
> Google Style §5.2.4 认为 `static final` 引用可变对象不算常量，
> 因此 Spring / Netty / Hadoop / JUnit 都写成小写 `logger` / `log`；
> 阿里手册与华为规范则要求 `LOGGER`。本项目存量 `log` 139 处、`logger` 136 处、`LOGGER` 5 处，
> **三种混用**。团队选择**阿里/华为风格统一为 `LOGGER`**：一是国内 review 习惯，
> 二是与「`static final` 一律大写」的直觉一致，减少记忆成本。
> 存量文件按「改动到哪个文件就改哪个文件」的方式收敛，不做一次性全库重命名。

**规则 20**：枚举常量用 UPPER_SNAKE_CASE；测试方法可用 `should_xxx_when_xxx` 下划线风格
（唯一允许下划线的位置）。
**规则 21**：SHALL NOT 用拼音 / 拼音缩写 / 无意义缩写命名（`getSj()`、`temp`、`flag2`）；
缩写词按单词处理（`NacosAwareConnector`，不写 `NACOSAwareConnector`）。

### 2.5 声明顺序

**规则 22**：类成员 SHALL 按以下顺序排列，各组之间用一个空行分隔：
① `static final` 常量 → ② 静态字段 → ③ 实例字段（含 `@Inject` 构造器注入字段）→
④ 构造器 → ⑤ 显式 `init()` / `close()` 方法 → ⑥ `public` 业务方法 →
⑦ `protected` / 包级方法 → ⑧ `private` 方法 → ⑨ getter / setter → ⑩ 内部类。
**规则 23**：重载方法 SHALL 相邻放置，不可被其它方法隔开。
**规则 24**：字段 SHALL NOT 分散声明在方法之间（禁止「方法 → 字段 → 方法」的插花写法）。

### 2.6 注释排版（针对「注释与字段脱节」类问题）

**规则 25**：**注释 SHALL 紧贴其描述的元素，中间 SHALL NOT 有空行**。

> **执行点**：Javadoc 形态由 `config/checkstyle.xml` 的 `RegexpMultiline` 规则强制
> （检测到「Javadoc 块 + 空行 + 元素」即报错）；Eclipse formatter 只负责保留存量空行、不会修复，
> 所以这类问题不能靠 `spotless:apply` 自动解决，必须手工删除空行。
> 单行注释的分节标题与字段分组标题不在本规则范围内，见规则 28。
这正是 `BattleSession.java` 中「`// 战斗创建时间` 写在上一段代码之后、与 `creationTime`
隔了三行空行」的问题形态——注释离元素越远，越容易在后续重构中被就地遗忘，
最终变成误导性注释。
**规则 26**：**字段注释一律用 Javadoc `/** ... */`，置于字段正上方**，不用 `//`：

```java
/** 战斗创建时间（毫秒），用于超时判定与生命周期统计。 */
private final long creationTime = System.currentTimeMillis();
```

Javadoc 比 `//` 的优势：IDE 悬停与调用点可见；且「必须紧贴元素」在 Javadoc 上被 IDE 与
Checkstyle 共同校验，`//` 无法校验。
**规则 27**：类 SHALL 有类级 Javadoc，说明**职责**而非复述类名；
`public` / `protected` 方法 SHALL 有 Javadoc，含 `@param`、`@return`；
`@throws` 只在抛出受检异常或需要调用方处理的运行时异常时写。
**规则 31（同名类）**：同一文件需要混用同名类时，至少一侧 SHALL 保留全限定名；
`static` 导入同理。判定某个同名类是否为可删的冗余实现时，SHALL 同时核查四个维度：
① 外部 import 引用、② Spring 注解、③ 全限定名字符串与反射、④ 同包与跨模块同包引用。
任一维度有活跃使用 SHALL NOT 删除。

> **为什么必须查四个维度**：只统计 import 引用会漏掉两类活跃使用——
> 同包引用不需要 import（如 `share.communication.MessageHandler` 被同包的 `MessageHandlerRegistry` 使用）；
> 跨模块同包引用同样查不到（历史上 `scene-server` 里包名仍为 `common.model` 的 `PositionTest`
> 即属此类；该测试已随 `common.model.Position` 于 2026-11-18 一并删除）。
> 这是 2026-10-31 治理同名类时连续两次误判后才发现的。

### 同名类：权威实现清单

同名类容易导错包，下表是 2026-10-31 核查后的**权威实现**，新增代码 SHALL 按此表引用：

| 用途 | 权威类 | 说明 |
|---|---|---|
| 消息处理器**注解** | `common.annotation.MessageHandler` | 82 处 import，框架扫描它注册 handler |
| 处理器基类 | `common.handler.SimpleMessageHandler` | 86 处 import，写 handler 时继承它 |
| 线程模型抽象类 | `common.thread.MessageHandler` | 1 处引用，属线程模型，不是上面两个的冗余 |
| 反序列化注解 | `common.annotation.MessageDeserializer` | 9 处 import |
| 反序列化接口 | `common.serializer.MessageDeserializer` | 5 处 import |
| 序列化 | `common.serializer.MessageSerializer` / `SerializerFactory` | — |
| 坐标（唯一权威） | `sceneserver.gameobject.base.Position` | lombok `@Data`，72 处 import；`common.model.Position` 已于 2026-11-18 按零生产调用的死代码删除 |

**已删除的冗余实现**（2026-10-31）：`common.message` 包下的 `MessageDeserializer`、`MessageSerializer`、
`SerializerFactory`、`MessageDeserializerFactory`、`SimpleMessageHandler`——四维核查确认零引用。
2026-11-18 补删该包最后的 `MessageHandler` 泛型接口及其 `VirtualThreadServerFramework`
注册重载、以及零生产调用的 `common.model.Position` 与 `PositionTest`（见 change
`remove-unused-early-java-classes`），`common/message/` 与 `common/model/` 随之删空。

同名类冲突时，`scripts/format-utils-shorten-fqn.py` SHALL 跳过并报告，保留全限定名，
不生成会造成类型歧义的 import（该行为已通过临时文件反向验证）。

#### 跨模块同名类（2026-10-31 核查，2026-11-16 复核订正 3 组）

| 组 | 共存方式 | 说明 |
|---|---|---|
| `BattleState` | 两个独立枚举，各模块自用 | `centralserver.user`（4 处 import）/ `sceneserver.battle.model`（25 处） |
| `Position` | **已收敛为一份** | `common.model.Position` 零生产调用、C++ 无对应，2026-11-18 连同 `PositionTest` 删除；唯一权威为 `sceneserver.gameobject.base`（lombok `@Data` 纯 DTO，72 处 import） |
| `QuestManager` | bean 名已错开 | central 侧 `centralserver.quest.QuestManager` 构造型注解已于 8.2d 清除，由 `CentralMiscConfiguration` 的 `@Bean("central-questManager")` 注册；common 侧 `common.quest.QuestManager` 为 `@Component`，按类 `@Import` 注册时 **bean 名是全限定名**，非默认短名 `questManager` |
| `CacheManager` | 显式名已错开 | `centralserver.cache.CacheManager` = `@Component("central-cacheManager")` / `common.share.cache.CacheManager` = `@Component("redisCacheManager")`；两侧均带 `@ConditionalOn*` 条件注解，all-in-one 原配置下条件未激活、均未被实例化 |
| `InventoryManager` | bean 名已错开 | central 侧 `centralserver.inventory.InventoryManager` 构造型注解已于 8.2d 清除，由 `CentralMiscConfiguration` 的 `@Bean("central-inventoryManager")` 注册；common 侧 `common.inventory.InventoryManager` 为 `@Component`，按类 `@Import` 注册时 **bean 名是全限定名**，非默认短名 `inventoryManager` |

> **2026-11-16 C 簇 FQN 复核**（见 change `audit-common-share-dead-beans`）：上述 3 组共 6 个类
> 分属 6 个不同 FQN；central 模块所有 `InventoryManager`/`QuestManager` 短名引用 import 的都是
> central 侧 FQN，common 侧 3 个 FQN 全库零 `import`，**无导错包**；6 类均无 `@Entity`/`@Table`/
> `extends JpaRepository`，无同表实体冲突（规则 32 不触发）；bean 名互异（FQN / `central-*` /
> `redisCacheManager`），启动日志无 `BeanDefinitionOverrideException`。2026-10-31 原表把 central 侧
> 记作 `@Service(...)`、common 侧记作「默认短 bean 名」，是治理时历史状态，已按实证订正。
> 按类 `@Import` 的 Spring bean 其 bean 名由 `AnnotationBeanNameGenerator` 生成为全限定名，
> 新增代码 SHALL NOT 依赖「`@Component` 默认短名」假设做 `getBean("xxxManager")` 反查。
| `BattleRoom` | 唯一权威：`centralserver.battle.model.BattleRoom` | 另一份 `centralserver.battle.BattleRoom` 与其同表（`@Table("battle_room")`）同名且零引用，**已删除**（见下） |
| `ReportGCMsgHandler` | 显式名已错开 | `@Component("centralReportGCMsgHandler")` / `("sceneReportGCMsgHandler")` |
| `ServerStatusHandler` | 显式名已错开 | `@Component("balance-serverStatusHandler")` / `("central-serverStatusHandler")` |

**规则 32（运行时注册名冲突）**：同名类在 Spring bean 与 JPA 实体层面同样会冲突，治理 SHALL 覆盖这一层：

- `@Entity` SHALL 显式指定 `name`（`setPackagesToScan` 扫描根包，默认实体名就是短名，两份同名实体会落在同一持久化单元）；
- 同名 Spring bean SHALL 显式指定 bean 名（项目惯例为模块前缀，如 `central-` / `balance-` / `scene`）；
- 两份 `@Entity` 映射同一张表且字段结构不同时 SHALL 收敛为一份，SHALL NOT 共存。

> **实例**：`centralserver.battle.BattleRoom`（`status` 为 `String`）与 `centralserver.battle.model.BattleRoom`
> （`status` 为 `BattleStatus` 枚举 + `maxPlayers`/`currentPlayers`）都指向 `@Table("battle_room")` 且都无 `@Entity(name)`，
> 而 `DatabaseConfig` 用 `setPackagesToScan("com.gzc.just.play.last.war")` 扫根包 → 两者在同一持久化单元、实体名重复，
> 会出现启动失败或后者静默覆盖前者（字段结构不同 ⇒ 静默的持久化行为不一致）。2026-10-31 已删除零引用的旧侧，
> 保留侧补 `@Entity(name = "BattleRoom")`。

**规则 28**：行内实现注释用 `//`，SHALL 置于被说明代码**上一行**（与代码同缩进）或**行尾**
（行尾注释前 SHALL 至少留一个空格）；SHALL NOT 置于被说明代码**下方**。
描述单个元素（下一句语句 / 下一个局部变量）的 `//` 注释 SHALL 紧贴该元素；
**分节标题**（`// ====== Getter和Setter ======`、`// ---- 各表加载 ----`）
与**字段分组标题**（`// 基础信息` + 空行 + 一组字段）SHALL 允许与后续元素之间保留空行——
它们描述的是一整组而非单个元素，强行紧贴会造成误读。这两类**不由 Checkstyle 强制**，依赖 review。

> **2026-10-31 决定**：方法内 `//` 注释与下一句语句之间的空行（约 40 处）**不批量清理**。
> 它们紧贴虽更符合规则 25，但区分「描述下一句」与「分组标题」无法自动化，
> 逐条人工判断的收益低于改动风险，因此维持现状。新增代码 SHALL 按规则 25 紧贴，不新增此类空行。
**规则 29**：**改代码必须同步改注释**：修改字段语义、方法返回值、逻辑分支时，
SHALL 同时更新其上方的 Javadoc；发现注释与代码矛盾 SHALL 立即修正，
SHALL NOT 保留「注释描述 A、代码做 B」的状态。
**规则 30**：Javadoc 首句 SHALL 是独立完整的陈述句（以句号结尾），其后可跟细节段落；
`TODO` / `FIXME` 保留英文以便检索，其后说明文字用中文。

## 3. Why

1. **存量已存在三种 logger 写法与大量机械性不一致**：`log` 139 / `logger` 136 / `LOGGER` 5、
   通配符 import 169 处、281 个文件带行尾空格。这些分歧每次 review 都要重新争一次，纯属浪费。
2. **注释与元素脱节是真实缺陷，不是审美问题**：`BattleSession.java:374` 的 `// 战斗创建时间`
   与其字段隔三行，读者无法确认它属于谁；后续插入字段后注释就失效了。
   规则 25/26 用「Javadoc + 紧贴 + 无空行」把这一形态直接堵死。
3. **只写文档不挂工具等于没有规范**：本仓库此前已多次出现「规范文档写了但没人执行」的情况。
   因此本规范强制配套 Spotless（自动排版）+ Checkstyle（命名与结构）作为执行点，见第 5 节。
4. **选择 4 空格 / 120 行宽 / 阿里风格命名，是为了与存量对齐**：
   存量 860/863 是 4 空格、98.5% 的行在 100 以内，改动成本最低；
   若改用 Google 的 2 空格 / 100 行宽，需要返工约 2400 行且产生无业务价值的巨量 diff。
5. **注释语言仍以中文为主体**：C++ 原件 `cpp_lastwar` 的注释是中文（GBK），
   移植时注释与 C++ 行号需要一一对照，中文注释才能与原件同构（见 `Java注释与日志语言规则.md`）。
   本规范不改变这一点，只规范排版。

## 4. 例外

- **生成产物**：`target/`、`generated-sources/` 下由 protobuf 生成的文件不改写、不检查。
- **无法折行的长字符串字面量**：日志消息模板、SQL、JSON、正则、`@DisplayName` 等长字符串，
  在不改变输出的前提下无法折行，允许超过 120 字符。该例外已在
  `config/checkstyle.xml` 的 `LineLength.ignorePattern` 中以 `.*"[^"]{80,}".*` 实现，
  **不需要**在代码里写 `// CHECKSTYLE:OFF`。
- **Javadoc 内容不被自动重排**：Spotless 的 Eclipse formatter 关闭了注释格式化
  （`format_javadoc_comments=false` 等），避免中文注释被折行破坏；注释内容由人工与 review 负责。
- **日志消息模板**仍按 `Java注释与日志语言规则.md` 用英文，不受本规范命名规则约束。
- **遗留代码**：存量文件按增量原则处理——改到哪个文件，就把该文件的 logger 名、import、
  行尾空格、字段注释一并按本规范收敛；SHALL NOT 为了格式单独发起全库重写。

## 5. How to apply

### 5.1 工具链（强制执行点）

规范挂四处执行点，全部随仓库分发：

| 执行点 | 位置 | 作用 |
|---|---|---|
| `config/eclipse-java-formatter.xml` | 仓库根目录 | Eclipse formatter 配置：4 空格、续行 +4、120 行宽、K&R、末尾换行、不重排注释 |
| `config/checkstyle.xml` | 仓库根目录 | 命名 / import / 空行 / 大括号 / Javadoc 结构等可枚举规则 |
| root `pom.xml` | `pluginManagement` | Spotless（`ratchetFrom=origin/main`，增量）+ Checkstyle 插件 |
| `.editorconfig` | 仓库根目录 | IDE 自动对齐（IntelliJ / VS Code 免配置） |

### 5.2 日常命令（两级：轻量门禁 + 完整重排）

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"

# 【一级·日常】只处理本次改动过的文件，改动极小：
#   import 排序 + 去未用 import + 去行尾空格 + 末尾补换行
mvn spotless:apply
mvn spotless:check        # 绑定 validate，跑 mvn compile 时自动执行

# 【二级·按需】完整重排（含 Eclipse formatter：缩进/续行/空行/折行），diff 较大
mvn spotless:apply@format-full

# 命名与结构检查：severity=warning，只报告不阻断构建
mvn checkstyle:check
```

**为什么分两级**：实测对 `BattleSession.java` 跑完整重排会产生 296 增 / 453 删的 diff
（续行缩进从 12 空格改为 8 空格、压缩连续空行、重排 import），业务改动会被格式噪音淹没；
轻量模式只产生 import 与空白的机械改动，业务 diff 一眼可辨。
需要彻底统一某个文件的排版时，单独跑二级命令，并把结果作为独立 commit 提交。

### 5.3 增量门禁策略（ratchetFrom）

Spotless 配置 `<ratchetFrom>origin/main</ratchetFrom>`：**只对相对 `origin/main` 有变更的文件生效**。
这样存量 863 个文件不会被一次性重写（避免无业务价值的巨量 diff），
而每个被业务改动的文件都必须顺手符合规范——即「破窗只修被触碰的窗」。
全库格式化的唯一时机是团队明确的「格式基线 commit」，需单独提出并单独 review。

Checkstyle 本身没有增量能力，报告会包含存量缺口。只看本次改动文件的违规：

```bash
git diff --name-only origin/main -- '*.java' | tr '/' '\\' > /tmp/changed.txt
mvn checkstyle:check 2>&1 | grep -aF -f /tmp/changed.txt
```

**存量清理进度**（openspec change `normalize-java-code-format`）：

| 模块 | 状态 | Checkstyle warning |
|---|---|---|
| `scene-server` | 已清理（2026-10-30） | 0 |
| `common` | 已清理（2026-10-31） | 0 |
| `gate-server` | 已清理（2026-10-31） | 0 |
| `login-server` | 已清理（2026-10-31） | 0 |
| `central-server` | 已清理（2026-10-31） | 0 |
| `balance-server` | 已清理（2026-10-31） | 0 |
| `robot-client` | 已清理（2026-10-31） | 0 |
| `all-in-one` | 已清理（2026-10-31） | 0 |

`scene-server` 批次实测：起点约 6900 条 → 0 条，分 4 个 `format-only` commit 提交，
全量测试 1012 个通过。
`common` 批次实测：起点 2387 条 → 0 条，分 4 个 `format-only` commit 提交（另加 1 个泛型参数收敛 commit），
全模块测试通过（scene-server 1012 + common 67 + 其余模块）。
`gate-server` 批次实测：起点 168 条 → 0 条，分 4 个 `format-only` commit 提交，全模块测试通过。
`login-server` 批次实测：起点 536 条 → 0 条，分 4 个 `format-only` commit 提交，全模块测试通过。
`central-server` 批次实测：起点 2357 条 → 0 条，分 4 个 `format-only` commit 提交，全模块测试通过。
`balance-server` 批次实测：起点 196 条 → 0 条，分 3 个 `format-only` commit 提交（重排后直接归零，无需额外收尾 commit），全模块测试通过。
`robot-client` 批次实测：起点 574 条 → 0 条，分 4 个 `format-only` commit 提交，全模块测试通过。
`all-in-one` 批次实测：起点 237 条 → 0 条，分 3 个 `format-only` commit 提交（重排后直接归零），全模块测试通过。

**存量清理已闭环**：八个模块 Checkstyle warning 约 13400 条 → 0 条。
此后不再有存量批次，格式维护只依赖增量门禁——Spotless 绑定 `validate` 且 `ratchetFrom=origin/main`，
只校验相对 `origin/main` 有变更的文件；`mvn spotless:apply` 可自动修复，`mvn checkstyle:check` 出报告。
其余模块按同一模板推进，每批单独 commit。

可复用脚本（`scripts/`，接受模块 src 路径作为参数）：
`format-utils-expand-star-imports.py`（展开通配符 import）、
`format-utils-rename-logger.py`（`static final Logger` → `LOGGER`）、
`format-utils-fix-braces.py`（单句 `if` 补大括号）、
`format-utils-shorten-fqn.py`（超长行的内联全限定类名改 import）。

### 5.4 IDE 配置

- IntelliJ：`Settings → Editor → Code Style → Java`，导入 `config/eclipse-java-formatter.xml`
  （Eclipse XML 可直接被 IDEA 导入）；或依赖仓库根目录 `.editorconfig`（IDEA 默认读取）。
- 保存时格式化 SHALL 关闭**全文件重排**，避免把同事未提交的行一并格式化掉；
  推荐只对「本次编辑的行」生效。

### 5.5 评审（MR/PR）检查项

1. 新增 / 修改的 logger 名为 `LOGGER`，常量为 `UPPER_SNAKE_CASE`
2. 新增 / 修改的文件无通配符 import、无未使用 import、import 分组正确
3. 新增字段的 Javadoc 紧贴字段上方，中间无空行
4. 无行尾空格、无 TAB、文件末尾有换行、无连续两行以上空行
5. 行宽未超 120（测试长字面量按例外处理）
6. `mvn spotless:check` 通过

## 6. 与现有文档关系

- `Java注释与日志语言规则.md`：管注释**语言**（中文）与日志**语言**（英文）；本文件管**排版**。
  两者结合的完整要求举例：字段上方写中文 Javadoc、日志模板写英文 `LOGGER.info("key={}", v)`。
- `源码与配置文件编码规则.md`：管编码（UTF-8 无 BOM）；本文件 2.1 节的换行符、末尾换行、
  行尾空格、TAB 是其补充，两者不冲突。
- `BattleSession拆分开发规则.md`：管 `BattleSession` 的**职责边界**（facade 化）；
  本文件管该文件的**排版与命名**，拆分改动时两者同时适用。
- 存量清理由 openspec change `normalize-java-code-format` 承载。

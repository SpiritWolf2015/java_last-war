---
status: current
owner: lastwar-docs
token: docs
updated: 2026-11-28
---

# 多 subagent 协作开发规范

> 适用仓库：`java_last-war`（C++ → Java 移植主线 + 日常变更）。
> 配套产物：`.codebuddy/workflows/*.js`（可调用 workflow）、本文件（共识与约束）。
> 状态：**试点阶段**。已落地 `porting-survey`，`porting-implement` / `change-review` 待试点评估后补。

---

## 1. 适用与不适用

**适用**（能拆成不相交工作集、且每份产出可独立验收）：

- C++ 模块考古 → `details/*.md` 沉淀（每模块一篇，文件天然不相交）
- 一个 openspec change 内多个**文件集不相交**的实施组
- 跨维度评审（语义一致性 / 规则合规 / 线程安全 / 测试充分性）

**不适用**（强耦合、全局副作用、需要人判断）：

- 会同时改同一批文件的重构（如 `BattleSession` 拆分本身）
- 全量构建 / 全量回归（并发跑 mvn 会撞本地仓库与端口）
- git 提交与推送（必须单点）
- openspec 归档（delta spec 同步 + `mv` 必须串行）

判据很简单：**能否写出一张"agent → 文件集合"且交集为空的表**。写不出来就别并行。

---

## 2. 三套 workflow

| ID | 名称 | 输入 | 并行形状 | 写权限 | 状态 |
|---|---|---|---|---|---|
| WF-1 | `porting-survey` | 一批 C++ 模块/主题（可指定 server） | 每模块一条 pipeline：检索 → 对抗验证 → 回写 | 只写 `docs/.../details/` | **已落地**（试点通过） |
| WF-2 | `porting-implement` | 一个 openspec change | 按所有权分组并行实施 → 合并后定向验证 | 写 Java + 测试 | **已落地**（试点通过：battle-hero-variety） |
| WF-3 | `change-review` | 一个 change 或 diff（留空则评工作区改动） | scout 锁定范围 → 四维度并行评审 → 每 finding 对抗验证 | 只读 | **已落地**（试点通过：确认 10 / 推翻 7 / 四维度全覆盖） |

### WF-3 的四个评审维度

| 维度 | 角色 | 评什么 |
|---|---|---|
| `rule-compliance` | `rule-compliance-reviewer` | 五条长期规则 + 已知陷阱 |
| `cpp-fidelity` | `cpp-archaeologist` | 与 C++ 原件是否一致、有没有照抄死代码 |
| `client-consistency` | `unity-client-archaeologist` | 协议下发与客户端解析是否对得上 |
| `test-coverage` | `test-backfiller` | 改动语义有没有定向测试覆盖 |

先由 `gap-analyst` 做 scout 锁定本次评审的文件清单，保证四个维度评的是同一批改动；
每个 finding 再过一轮 `rule-compliance-reviewer` 的对抗验证（默认判为不成立）。
**验证输出无法解析时一律按不成立处理**，绝不静默当成确认；
scout 拿不到文件清单则直接中止，不基于空范围假装评审过。

调用方式：**新建或改过的 workflow 必须用 `scriptPath`**——registry 不会即时收录新文件，
用 `name` 会报 `not found in registry`：
`Workflow({ scriptPath: ".../.codebuddy/workflows/porting-survey.js", args: "..." })`。
只有用户明确要求多 agent 编排时才调用；日常任务用单个 `Agent`。

---

## 3. 角色（已固化到 `.codebuddy/agents/`）

角色已固化成**项目级自定义 subagent 类型**（Markdown + YAML frontmatter，优先级高于用户级）。
每个定义文件**内嵌了 §4 的约束块**，所以通过 `agentType`（workflow）或 `subagent_type`（Agent 工具）
调用时自动携带项目约束，不必再手工拼 BRIEF。

| 角色 | 定义文件 | 工具 | 职责 | 状态 |
|---|---|---|---|---|
| `cpp-archaeologist` | `agents/cpp-archaeologist.md` | Read/Grep/Glob/Bash（**只读**，禁写入工具） | **全部 C++ 服务器**考古（按 server token 切换：ss/cs/gs/ls/bs/lg/robot/share/ucore/proto/all）；不回写文档，交 doc-syncer | **已验证**（试点，ss） |
| `gap-analyst` | `agents/gap-analyst.md` | 只读 | 七维差异清单，P0/P1/P2 分级；WF-3 中兼做 scout 锁定评审范围 | **已验证**（WF-3 scout） |
| `java-implementer` | `agents/java-implementer.md` | 全工具 | 按差异清单改 Java，严守文件所有权 | **已验证**（WF-2 试点） |
| `test-backfiller` | `agents/test-backfiller.md` | Read/Grep/Glob/Bash/Write/Edit | 补定向测试，只跑 `-Dtest=` | **已验证**（WF-2 verify） |
| `rule-compliance-reviewer` | `agents/rule-compliance-reviewer.md` | 只读 | 专查 `.codebuddy/rules/` 五条红线与已知陷阱 | **已验证**（WF-3 rule-compliance 维度） |
| `doc-syncer` | `agents/doc-syncer.md` | Read/Grep/Glob/Bash/Write/Edit | 回写 details/`00`/`06`/`08` + openspec delta spec | **已验证**（试点 write 阶段） |

| `unity-client-archaeologist` | `agents/unity-client-archaeologist.md` | 只读 | Unity 客户端考古：客户端如何解析/表现服务端消息，用于**交叉验证**服务端语义 | **已验证**（WF-3 client-consistency 维度） |

**维护提醒**：约束是**内联复制**的（agent 之间没有共享机制）。修改 §4 任何一条，
必须同步修改全部 **7** 个定义文件，否则不同角色会拿到不同版本的规则。

### C++ 考古的 server token（考古范围不只 SceneServer）

移植主线虽然是 SceneServer 战斗逻辑，但联调会暴露其它服务器仍是最小闭环
（例如 `port-cpp-battle-finish-rules` 就牵涉 CS 侧）。因此考古必须能按服务器切换：

| token | 搜索根 | 典型主题 |
|---|---|---|
| `ss`（默认） | `SceneServer` | 战斗核心、出兵、视野、AI |
| `cs` | `CentralServer` | 匹配、战报、持久化、排行榜 |
| `gs` | `GateServer` | 转发与会话 |
| `ls` | `LoginServer` | 登录与令牌 |
| `bs` | `BalanceServer` | 服务器列表下发 |
| `robot` / `share` / `ucore` / `lg` | 对应目录 | 机器人、共享库、基础库、日志 |
| `proto` | `ThirdFunc/ProtoFile` | **协议契约（唯一真相）** |
| `all` | 全部第一方 | 跨服务器扫 |

检索：`python .codebuddy/scripts/search_cpp_server.py <关键字> --server cs`（`--list-servers` 看全部）。
⚠ 常规检索排除 `ThirdFunc/`，但**协议就在 ThirdFunc/ProtoFile 下**——查协议必须用 `--server proto`，
否则会 0 命中。脚本遇到 0 命中会直接报 `[FATAL]`，不要当成"没有这段代码"。

### 双源交叉验证（C++ 服务端 + Unity 客户端）

只挖 C++ 不够：客户端怎么解析、怎么表现，是判断"服务端发得对不对"的另一半证据。
联调发现前后端行为不一致时，用 `unity-client-archaeologist` 从客户端反推：

1. 从 proto 定消息（`--server proto`）——**协议真相在服务端 proto，不在 C# 生成类**
2. 在 `unity_lastwar/Assets/Scripts` 找该消息的处理位置（战斗逻辑在 `GameCtrl/GamePlay/`）
3. 对比三层：**客户端期望** / **服务端现状** / **差异与影响**

注意：Unity 客户端与 C++ 工程**都是只读**，产出只落在 `java_last-war`。

验证方式：`Agent({ prompt: "只回答你的角色名与 C++ 目录真名", subagent_type: "cpp-archaeologist" })`
——若答得出 `cpp_lastwar`（无连字符）说明定义已正确加载。

---

## 4. 共享 brief

子 agent 看不到主对话上下文，约束必须显式给到。

**首选**：用 §3 的固化角色（约束已内嵌），不必手工注入。

**兜底**：若某个 agent 不方便用固化角色（例如临时起一个通用 agent），以下块
**必须原样拼在 prompt 开头**，由 workflow 脚本用常量 `BRIEF` 拼接，不允许省略。
（`porting-survey.js` 目前是双保险：既指定 `agentType` 也拼了 BRIEF。）

```text
【项目约束 · 违反即为缺陷】
1. **外部源码一律只读**（C:/lastWar/Server_2015021/cpp_lastwar 与 .../unity_lastwar）：
   只允许 Read/Grep/Glob，禁止 Write/Edit/MultiEdit/格式化/批量替换，
   **也不得用 Bash 或任何其它间接方式写入**。两者均不受本 Java 项目的 Git 管理，
   误写无法回滚，是唯一原件。引用一律用绝对路径。C++ 文件是 GBK+CRLF，Read 能正确解码。
2. 所有产出只落在 java_last-war 内。
3. 检索 C++ 优先用（注意目录名是 cpp_lastwar，不是 cpp_last-war）：
   python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py <关键字> --include-docs
   该脚本定位不到 C++ 根会直接报错退出。**SCANNED FILES 为 0 时必须停下来排查，
   不得基于空检索结果下任何结论。**
4. 检索范围排除 CommonCPlus/ 与 ThirdFunc/（10105 + 2314 个第三方库文件，噪声极大，
   不是移植对象）。第一方代码约 560 个文件：SceneServer 260、CentralServer 116、
   LoginServer 37、Share 36、GateServer 30、Robot 39、BalanceServer 12、ELogging 18。
5. 禁止照抄 C++ 死代码：移植某段逻辑前先确认它在 C++ 侧确有调用点。
6. Batch 下跑 mvn 必须前置：export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"
   （默认 JAVA_HOME 是 JDK11，不切一定编译失败）。
7. 禁止 git push / 任何把改动发到远端的动作。
8. 红线：BattleSession 只做线程边界+系统装配+facade（见 .codebuddy/rules/）；
   虚拟线程必须走 VirtualExecutors；禁止手写 static getInstance() 单例。
9. 同名类泛滥，导包前先确认全限定名：MessageHandler / MessageDeserializer /
   SimpleMessageHandler / SerializerFactory 各有 2~3 份。
10. 你只需完成自己那份工作。发现别的模块有问题 → 写进产出的"越界发现"字段，不要自己动手改。
```

---

## 5. 文件所有权 manifest

WF-2 实施阶段的前置产物，格式：

```text
group-1  sight      → scene-server/.../sight/*.java, scene-server/src/test/.../Sight*Test.java
group-2  spawn      → scene-server/.../battle/system/BattleSpawnSystem.java, ...
group-3  guide      → scene-server/.../battle/session/GuideBattleSession.java, ...
shared   (禁止并行) → BattleSession.java, BattleActorRuntime.java
```

规则：

- 组间文件集合**交集必须为空**；出现交集 → 合并成一组或改串行。
- `shared` 行的文件任何并行阶段都不得触碰，只能由主 agent 单点改。
- 测试文件随所属生产代码归组；跨组的集成测试归 `shared`。
- 每个组跑完只执行自己组内的定向测试（`mvn -pl scene-server -Dtest=XxxTest test`）。

---

## 6. 构建 / 测试 / Git 边界

| 动作 | 谁可以做 | 说明 |
|---|---|---|
| 定向测试 `-Dtest=` | 各 implementer / test-backfiller | 可并发，前提是测不同测试类 |
| 全量 `mvn test` | **仅主 agent**，合并后一次 | 并发 mvn 会撞 `~/.m2` 与端口 |
| `mvn install -pl common` | 仅主 agent | 改 proto 后必须单点执行，其它模块才看得到 |
| `git add` / `git commit` | **仅主 agent** | 子 agent 不 commit，保持 reflog 单点可追溯 |
| `git push` | **谁都不可以** | 见 `.codebuddy/rules/Git操作边界规则.md` |
| openspec 归档 | 仅主 agent | delta spec 同步 + `mv` 必须串行 |

---

## 7. 结构化产出与对抗验证

**产出必须结构化**——但**本会话的 workflow 运行时不提供 `StructuredOutput` 工具**，`agent()` 的
`schema` 选项不可用（2026-10-26 首次试点三个模块因此全被判 null，17 分钟白跑）。
agent 会去找这个工具、找不到就把 JSON 写进最终文本，`schema` 取不到结果 → 该项变 `null`。

因此改用**「prompt 钉死字段名 + 文本解析」**：prompt 里给出一字不可改的 JSON 模板，
主脚本用 `parseJSON()` 剥掉 ```json 围栏后解析；解析失败重试一次，再失败判该模块失败。
考古的最小字段模板（**字段名会在无 schema 时漂移，必须钉死**）：

```json
{
  "module": "string",
  "entry_points": ["文件:行号 函数签名"],
  "main_chain": ["调用链步骤"],
  "algorithm_semantics": "算法语义，不是函数名罗列",
  "design_reason": "为什么这样设计 + 主要优缺点",
  "java_migration_hint": "落点目录 + 需要注意的差异",
  "dead_code_risk": "哪些片段在 C++ 侧无调用点",
  "out_of_scope_findings": "越界发现（只报告不动手）",
  "confidence": "high | medium | low"
}
```

`confidence: low` 或 `entry_points` 为空 → 直接判该 agent 失败，不进入汇总。

**对抗验证**：关键结论过一轮反证 agent，prompt 明确写
「默认判为不成立；除非你能在 C++ 源码里找到确凿证据」。`dead_code_risk`
与规则合规结论尤其要过这一轮——子 agent 最容易在这两点上产出"看起来对"的错误结论。

---

## 8. 静默失败防线

多 agent 会把单 agent 的静默失败放大 N 倍。已知必须防的：

1. **检索 0 命中**：`SCANNED FILES: 0` 视为失败（已修脚本使其直接报错退出，不再回退到父目录）。
2. **agent 返回 null**：`agent()` 失败返回 `null`，`parallel`/`pipeline` 不 reject。
   汇总前必须 `.filter(Boolean)`，并 `log()` 丢弃了哪几项——静默截断会被读成"已覆盖全部"。
3. **假成功**：agent 报告"已完成"不等于文件真的改了。主 agent 必须 `git diff --stat` 抽查。
4. **CRLF 噪音**：批量 `sed -i` 会把 CRLF 改 LF，提交前用 `git diff --quiet` 筛掉假改动。
5. **越界写入**：子 agent 声称“顺手改了另一处”一律回退，改由主 agent 在串行阶段处理。
6. **字段名漂移**：无 schema 时各 agent 会自行发挥字段名（实测三个 agent 用了
   `call_chain` / `call_chains`、`java_landing` / `java_landing_points` 三套命名）。
   prompt 必须给 JSON 模板并要求“字段名一字不改”，主脚本按固定字段解析，缺字段即判失败。
7. **验证结果解析失败**：一律按 `refuted=true`（不成立）处理，**绝不**静默当成“验证通过”。

---

## 9. 试点与推广

1. **已落地**：`porting-survey`（WF-1）。选它做首个试点，因为它是只读 + 写独立 docs，
   文件所有权天然不相交，能用最低风险验证 brief 注入、schema 产出、对抗验证三件事。
2. **试点验收**：拿 2~3 个真实模块跑一遍，检查产出文档是否满足
   `details/00-索引与写作约定.md` 的结构要求（背景→结论摘要→关键类→主链→技术细节→
   设计原因→优缺点→Java迁移提示→源码定位）。
3. **通过后**：把角色固化进 `.codebuddy/agents/`，再落 `porting-implement`（WF-2），
   此时才引入所有权 manifest 机制。
4. **最后**：`change-review`（WF-3）。

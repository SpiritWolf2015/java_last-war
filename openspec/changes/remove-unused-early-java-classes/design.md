## 决策 1 · 按四维核查判定死代码，不按 import 数

`Java代码格式规范.md` 规则 31 要求判定同名类能否删除须查四个维度：外部 import、
Spring 注解、全限定名字符串与反射、同包与跨模块同包引用。本轮实测：

| 维度 | `common.message.MessageHandler` | `common.model.Position` |
|---|---|---|
| 外部 import | 0 | 0 |
| Spring 注解 / bean 注册 | 0 | 0 |
| 全限定名字符串与反射 | 1 处：`VirtualThreadServerFramework.java:112` 重载 | 0 |
| implements / 继承 | 0（`ThreadedMessageHandlerAdapter` 继承的是 `common.thread.MessageHandler`） | 0 |
| 同包 / 跨模块同包 | `common/message/` 仅此一个文件 | 仅跨模块同包的 `PositionTest`（13 用例） |

`common.message.MessageHandler` 唯一引用是 `VirtualThreadServerFramework:107-139` 的
`registerHandler(common.message.MessageHandler)` 重载；而 `MessageHandlerScanner:60-61`
只把 `SimpleMessageHandler` 交给 `:101` 重载，故该泛型重载从未被调用，是孤立死路径。
两者一起删，编译才不会断。

`common.model.Position` 的生产调用点为零，唯一活跃引用是 `PositionTest`。归档
`2026-10-31-resolve-duplicate-class-names/tasks.md:9` 明确记载当年「因 PositionTest 恢复，不删」，
即它存在的唯一理由就是那份测试 —— 删类 SHALL 连测试一并删除。

## 决策 2 · C++ 侧无对应，确认是早期 Java 自造

- C++ 消息分发是 `typedef INT32 (CSSBattleMgr::*PFCSMsgHandler)(const char*, int)` +
  `std::map<INT32, PFCSMsgHandler>`（`SSBattleMgr.h:20-26`），靠 msgId → 成员函数指针表，
  没有「处理器接口」这一抽象。
- C++ `SceneServer/` 与 `Share/` 全库无 `CPosition` / `struct Position` / `GetDirection` /
  `"East"` / `"West"` / `"North"` / `"South"`；`common.model.Position.getDirection()` 返回
  英文方位字符串属教学式自造。真实坐标对齐在 `sceneserver.gameobject.base.Position`
  （lombok 纯 DTO）与 `Vector3`。
- 两个文件 git 历史最早均为 `77aa9d8c cpp to java,phase2 over,but build error`，
  之后只有 format-only / 注释语言清理，无功能演进。

## 决策 3 · 先修订契约再删（关键）

`duplicate-class-name-governance` spec 的 Scenario「语义不等价的同名类不得互相替换」
点名「一个带 `distanceTo`/`getDirection` 行为、另一个是 lombok 纯 DTO」，
THEN 写「两侧都保留，SHALL NOT 以『重复』为由删除」。该条款写于 2026-10-31，
当时假设两者都在用；按现行代码事实它已失效。

按项目「发现既往 change 记为完成但实际有缺口 SHALL 另开 change 登记，不静默放过」的口径，
本 change 用 `MODIFIED Requirements` 修订该 Scenario：保留「语义不等价、SHALL NOT 互相替换」
的原则，但补充「若一侧经四维核查确认零生产调用且 C++ 无对应，SHALL 连同仅服务于它的测试
一并删除」。归档 change 原文件不改写，只交叉引用。

## 决策 4 · 文档订正清单（含过时的「必须保留」结论）

| 文件 | 位置 | 订正 |
|---|---|---|
| `CODEBUDDY.md` | `:100-101` | `-Dtest=PositionTest` 示例 → `-Dtest=GameObjectTest` |
| `CODEBUDDY.md` | `:226-228` | 删「接口是 `common.message.MessageHandler`（8 处活跃）」条目 |
| `CODEBUDDY.md` | `:230-231` | 改为「`common/message/` 整包已删除」 |
| `CODEBUDDY.md` | `:232-233` | 删「两份 Position 语义不等价」条目，改为唯一权威坐标类 |
| `README.md` | `:277-278` | 同步替换失效的 `-Dtest=PositionTest` 示例 |
| `Java代码格式规范.md` | `:130` | 「跨模块同包」例子改为历史说明（该测试已随类删除） |
| `Java代码格式规范.md` | `:140` | 删「消息处理器接口」行 |
| `Java代码格式规范.md` | `:146-147` | 删「坐标（带行为）」行，纯 DTO 行改为唯一权威 |
| `Java代码格式规范.md` | `:149+` | 「已删除的冗余实现」段补记本轮两个类 |
| `duplicate-class-name-governance/spec.md` | `:76-80` | 见决策 3（归档时同步主 spec） |

归档 `2026-10-31-resolve-duplicate-class-names/design.md:49-55` 的「必须保留」结论
与 `tasks.md:9` 的恢复记录**保留原貌**，不改写历史文件。

## 决策 5 · 不改动的边界（Non-Goals）

- 不引入 Lombok、不重构 `GameUnit`（属下一批 `battle-pojo-anemia` 门禁收紧的范围）。
- 不动 `sceneserver.gameobject.base.Position` / `Vector3` / `SimpleMessageHandler` 等在用类。
- 不动 `docs/cppToJava/phase4/` 下提到 `PositionTest` 的历史报告（历史记录，只增不覆盖）。
- 不改 `VirtualThreadServerFramework` 的 `ChannelHandlerContext` import（`:146/:252` 仍在用）。

## 验收准则

- `git rm` 后全库 grep `common.message.MessageHandler` / `common.model.Position` /
  `PositionTest` 的**代码引用**为零（文档里的历史说明除外）。
- `mvn clean install -DskipTests` 与全量 `mvn test` 通过。
- `openspec validate --changes` 通过；归档后主 spec 与 delta 一致。
- `check_all.py` 端到端通过（编码 / spotless / checkstyle / `*ContractTest`）。

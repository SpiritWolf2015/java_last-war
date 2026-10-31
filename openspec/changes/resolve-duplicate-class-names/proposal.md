## Why

`common` 批次清理存量格式时踩到一个具体的坑：把超长行里的内联全限定类名改成 import 后，
`MessageHandlerScanner` 与 `MessageDeserializerRegistry` 直接编译失败——
同一个文件里要同时用 `annotation.MessageHandler` 和 `message.MessageHandler`、
`annotation.MessageDeserializer` 和 `serializer.MessageDeserializer`，
任何一侧用简单名 import 都会让另一侧变成类型歧义。

这不是格式问题，是**类结构问题**。全库实测有 **14 组同名类**，其中 `common` 模块的消息处理系列最严重：

| 类名 | 同名份数 | 权威实现 | 冗余/孤立实现 |
|---|---|---|---|
| `MessageHandler` | 4 | `annotation`（注解，82 处 import） | `message`（0）、`share.communication`（0）、`thread`（1） |
| `MessageDeserializer` | 3 | `annotation`（注解，9）、`serializer`（接口，5） | `message`（0） |
| `MessageSerializer` | 2 | `serializer`（2） | `message`（0） |
| `MessageDeserializerFactory` | 2 | — | `message`（0）、`serializer`（0） |
| `SerializerFactory` | 2 | `serializer`（1） | `message`（0） |
| `SimpleMessageHandler` | 2 | `handler`（抽象类，86） | `message`（0） |

关键发现：**`common.message` 包是一个自洽但完全孤立的平行实现**——
包内 6 个类（`MessageHandler` / `MessageDeserializer` / `MessageSerializer` /
`MessageDeserializerFactory` / `SerializerFactory` / `SimpleMessageHandler`）只在本包内互相引用，
**外部 import 引用数为 0，且全部没有 `@Component`/`@Service` 等 Spring 注解**（不会被组件扫描实例化）。
这是早期实现的遗留，与后来演进出的 `common.handler` / `common.serializer` / `common.annotation` 三包重复。

不治理的代价有三个：

1. **导错包是高频事故**，CODEBUDDY.md「已知陷阱」第 2 条已经点名，但只写了"导错包是高频错误"，
   没有从结构上消除它。
2. **机械清理被阻塞**：任何"内联 FQN 改 import"的重构在含同名类的文件里都不可用，
   行宽只能靠折行绕开——后续 5 个模块的格式清理会反复撞上。
3. **死代码会持续误导移植**：C++ 移植时新人照着 `common.message` 的旧接口写新 handler，
   而框架实际扫描的是 `common.handler.SimpleMessageHandler`，写完才发现注册不上。

## What Changes

- **删除四维核查确认的冗余实现**（7 个文件）：`common/message/` 下的 `MessageDeserializer`、
  `MessageSerializer`、`SerializerFactory`、`MessageDeserializerFactory`、`SimpleMessageHandler` 五个类，
  加上 `common/share/communication/MessageHandler.java` 与 `common/model/Position.java`。
- **保留 `common/message/MessageHandler`（对原方案的重要修正）**：实施前核查发现它不是死代码——
  框架以**全限定名形式**活跃使用它：`MessageHandlerScanner` 8 处（含 `getBeansOfType(...MessageHandler.class)`
  查找泛型处理器）、`VirtualThreadServerFramework:99` 1 处（注册处理器）。
  它此前「import 引用为 0」恰恰是因为要避开同名类歧义而写全限定名——
  这是本次核查最重要的发现，也说明**只统计 import 引用会漏掉 FQN 形式的活跃使用**。
  本 change 不删它，并把这一事实写进权威实现清单。
- **保留并明确"权威实现"清单**：`common.annotation.MessageHandler`（注解）、
  `common.handler.SimpleMessageHandler`（处理器基类）、
  `common.serializer.MessageDeserializer` / `MessageSerializer` / `SerializerFactory`、
  `common.annotation.MessageDeserializer`（注解）。清单写入规范文档。
- **规范层固化两条约束**：
  1. 同名类 SHALL NOT 用简单名 import（同文件混用时必须保留全限定名或避免混用）；
  2. `format-utils-shorten-fqn.py` 遇到同名类冲突 SHALL 放弃 import 并回退为折行。
- **更新 CODEBUDDY.md「已知陷阱」**：从"导错包是高频错误"升级为"权威实现清单 + 已删除的冗余包"。

**非目标**：不动 `annotation.MessageHandler` / `serializer.MessageDeserializer` 的名字
（它们语义不同且都在用，重命名收益低于改动成本）；不处理跨模块的同名类
（`BattleState` / `Position` / `QuestManager` / `CacheManager` / `InventoryManager` /
`BattleRoom` / `ReportGCMsgHandler` / `ServerStatusHandler`），这些另开 change；
不改任何业务逻辑与 C++ 移植语义。

## Capabilities

- **New Capabilities**：`duplicate-class-name-governance` —— 同名类的治理口径：
  如何判定冗余、删除前必须核查什么、权威实现清单记在哪里、清理工具遇到冲突如何回退。
- **Modified Capabilities**：无。

## Impact

- **代码**：删除 `common/src/main/java/.../common/message/` 整个包（6 个文件）、
  `common/share/communication/MessageHandler.java`、`common/model/Position.java`。
  预期零编译影响（外部引用数为 0），但 SHALL 以全模块编译 + 全模块测试作为验收。
- **风险**：若某个类被反射（类名字符串）引用，静态 import 统计会漏掉——
  因此 tasks 1.x 要求先做反射与字符串形式的全库核查，核查不通过则不删该文件。
- **架构原则（A1–A9）**：本 change 删除的是 Java 侧自建的冗余骨架，
  不涉及 C++ 语义（A6），不动消息路由唯一归属（A7），不动线格式（A8）。
- **后续**：跨模块同名类（8 组）另开 change 处理，复用本 change 建立的 spec。

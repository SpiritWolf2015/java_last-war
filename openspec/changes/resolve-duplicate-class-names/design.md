## Context

问题的直接来源：common 批次做「超长行的内联全限定类名改 import」时，
MessageHandlerScanner 与 MessageDeserializerRegistry 编译失败——同一文件要同时用到
annotation.MessageHandler 和 message.MessageHandler、annotation.MessageDeserializer 和
serializer.MessageDeserializer，任何一侧用简单名 import 都会让另一侧类型歧义。
当时改用折行绕开，但根因没消除。

全库实测（863 个 java 文件扫描）有 14 组同名类。按引用分布分成三类：

**A 类：孤立平行实现（本 change 处理）**

common.message 包 6 个类互相引用、外部 import 引用数全部为 0、全部无 Spring 注解：
MessageHandler（接口）、MessageDeserializer（接口）、MessageSerializer（接口）、
MessageDeserializerFactory、SerializerFactory、SimpleMessageHandler（抽象类）。
另有 common.share.communication.MessageHandler（0 引用）、common.model.Position（0 引用）。

**B 类：活跃但同名（保留，靠规范约束）**

annotation.MessageHandler（注解，82 处 import）与 serializer / thread 包同名类；
annotation.MessageDeserializer（注解，9）与 serializer.MessageDeserializer（接口，5）。
它们语义不同、都在被使用，冲突只在同文件混用时发生。

**C 类：跨模块同名（另开 change）**

BattleState（central 4 / scene 25）、Position（common 0 / scene 72）、
QuestManager（central 3 / common 0）、CacheManager、InventoryManager、
BattleRoom（central 内部 2 份）、ReportGCMsgHandler（central / scene）、
ServerStatusHandler（balance / central）。其中 common.share.cache.CacheManager、
common.inventory.InventoryManager、common.quest.QuestManager 带 Spring 注解，
属于被组件扫描实例化的运行时活跃类，即使 import 引用为 0 也不可删。

## Goals / Non-Goals

**Goals:**

- 删除 A 类孤立平行实现，把 MessageHandler / MessageDeserializer 等名字的歧义降到最低。
- 建立「冗余同名类」的判定与删除流程（含反射核查），让后续 C 类治理有章可循。
- 固化两条约束：同名类不得用简单名 import；清理工具遇冲突回退为折行。

**Non-Goals:**

- 不重命名 B 类活跃类（成本高于收益，见决策 2）。
- 不处理 C 类跨模块同名类（另开 change）。
- 不改任何业务逻辑、不动 common.handler / common.serializer / common.annotation 的现有 API。

## Decisions

**决策 0（实施前核查得出，推翻原假设）：`common.message.MessageHandler` 必须保留**

原方案按「外部 import 引用为 0」判定整个 `common.message` 包为死代码。实施前的字符串级核查发现：
`MessageHandlerScanner`（8 处）与 `VirtualThreadServerFramework:99`（1 处）**以全限定名形式**活跃使用
`common.message.MessageHandler`，用于查找与注册泛型消息处理器 bean。
它没有 import 恰恰是因为同文件要用 `annotation.MessageHandler`（注解），
必须靠全限定名区分——**import 引用数不是活跃度的可靠指标，必须做 FQN 级核查**。

据此修正删除清单：保留 `common/message/MessageHandler`（它只依赖 `io.netty.channel.ChannelHandlerContext`，
不引用同包任何类，删除其余 5 个后仍可独立存在），删除同包另外 5 个类。
这一修正已同步进 proposal 与 tasks。

**决策 1：删除 A 类，而不是重命名或保留**

数据支撑：6 个类的外部 import 引用数均为 0，且全部无 @Component / @Service / @Repository
等注解（不会被组件扫描实例化），只在本包内互相引用。这是早期实现的遗留，
与后来演进出的三包（annotation / handler / serializer）功能重复。
备选方案「重命名保留」会让死代码继续存在并持续误导移植工作，不采纳。

**决策 2：B 类保留原名，靠规范约束而非重命名**

annotation.MessageHandler（82 处 import）与 serializer.MessageDeserializer（5 处）都在活跃使用，
重命名要动几十个 handler 类上的注解，收益（消除偶发歧义）远低于改动成本与回归风险。
改为约束：同名类 SHALL NOT 用简单名 import；format-utils-shorten-fqn.py 遇冲突回退折行。
这一条已在 common 批次被验证可行（MessageHandlerScanner / MessageDeserializerRegistry 用折行解决行宽）。

**决策 3：删除前必须做反射与字符串核查**

静态 import 统计有三个盲区：反射（Class.forName）、字符串形式的类名（配置、注解属性）、
组件扫描（已通过 Spring 注解单独核查）。因此 tasks 1.x 要求对拟删除的每个类做全库字符串级核查，
核查不通过则不删该文件，宁可留着也不误删。

**决策 4：C 类不在本 change 处理**

跨模块同名类涉及 central / scene / balance 三个模块，且部分带 Spring 注解（运行时活跃），
判定与删除的风险显著高于 A 类。本 change 只建立治理口径（spec），具体的 C 类清理各开 change。

## Risks / Trade-offs

- **[误删被反射引用的类]** → 决策 3 的字符串级核查；核查不通过则不删；删除后全模块编译 + 测试兜底。
- **[误删 Spring bean]** → 已单独核查 Spring 注解：A 类 6 个类全部无注解；
  common.share.cache.CacheManager / InventoryManager / QuestManager 带注解，明确排除在本 change 之外。
- **[删除后影响移植参考]** → common.message 是 Java 自建骨架，不是 C++ 移植产物，
  删除不影响任何 C++ 语义（A6）；且它本身就是「看起来可用但框架不认」的误导源。
- **[行宽问题回归]** → MessageHandlerScanner / MessageDeserializerRegistry 的超长行已用折行解决，
  删除冗余类后这些 FQN 引用会自然减少。

## Migration Plan

1. 核查：对 8 个拟删除类做 import / 反射 / 字符串 / Spring 注解四维核查。
2. 删除：整包删除 common/message/，单文件删除 share/communication/MessageHandler.java、model/Position.java。
3. 规范固化：format-utils-shorten-fqn.py 增加同名类检测（冲突则跳过并报告）；
   规范文档新增「同名类权威实现清单」与「同名类不得用简单名 import」。
4. 验证：mvn clean install -DskipTests 全模块编译 + mvn test 全模块测试。
5. 文档：更新 CODEBUDDY.md「已知陷阱」第 2 条。
6. 回滚：纯删除改动，git revert 即可完整恢复。

## Open Questions

- common.model.Position（0 引用）是否与 sceneserver.gameobject.base.Position（72 引用）语义等价？
  若等价则删，若它是协议侧（pb 相关）的独立模型则保留——需在核查阶段确认。
- common.thread.MessageHandler（抽象类，1 处引用）是否也应收敛进 common.handler 包？
  本 change 倾向保留（它属于线程模型，虚拟线程使用规则涉及该包），留待核查后决定。

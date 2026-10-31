## 1. 删除前核查（任一维度不通过则不删）

- [x] 1.1 复核 8 个拟删除类的外部 import 引用数（全部为 0）
- [x] 1.2 核查 Spring 注解：8 个类均无 @Component / @Service / @Repository / @Entity 等注解
- [x] 1.3 全库字符串级与反射核查：
      发现 common.message.MessageHandler 有 9 处 FQN 活跃使用（MessageHandlerScanner 8 + VirtualThreadServerFramework 1）→ 判为活跃
- [x] 1.4 核查同包与跨模块同包引用（import 统计的盲区）：
      ① share.communication.MessageHandler 被同包的 MessageHandlerRegistry / MessageBus 使用 → 恢复，不删；
      ② common.model.Position 被 scene-server 中包名仍为 common.model 的 PositionTest 使用（300 行测试）→ 恢复，不删
- [x] 1.5 确认 Position 语义：common.model.Position 含 distanceTo / isWithinDistance / getDirection，
      scene.gameobject.base.Position 是 lombok 纯 DTO，**两者不等价**，推翻原「等价可删」假设
- [x] 1.6 确认 common.thread.MessageHandler（ThreadedMessageHandlerAdapter 1 处 import）保留不动

## 2. 删除冗余实现

- [x] 2.1 删除 common/message/ 下 5 个类：MessageDeserializer、MessageSerializer、SerializerFactory、MessageDeserializerFactory、SimpleMessageHandler
- [x] 2.2 share.communication.MessageHandler：核查发现同包活跃使用，**已恢复，不删**
- [x] 2.3 common.model.Position：核查发现跨模块同包测试依赖且语义不等价，**已恢复，不删**
- [x] 2.4 保留 common/message/MessageHandler（框架活跃使用，见决策 0）
- [x] 2.5 提交为独立 commit（60e44cfd），message 说明四维核查依据与两次误判纠正

## 3. 规范与工具固化

- [x] 3.1 scripts/format-utils-shorten-fqn.py 增加同名类冲突检测：与文件已有 import 同名时跳过并报告，保留全限定名
- [x] 3.2 临时文件反向验证冲突检测生效（报告 SKIP 且文件未被改动）
- [x] 3.3 规范文档新增规则 31（四维核查要求）与「同名类：权威实现清单」
- [x] 3.4 更新 CODEBUDDY.md「已知陷阱」第 2 条：从「导错包是高频错误」升级为权威实现清单 + 已删除的冗余包 + 判定方法

## 4. 验证

- [x] 4.1 mvn clean install -DskipTests 全模块编译通过
- [x] 4.2 mvn test 全模块测试通过（scene-server 1012 + common 67 + 其余模块）
- [x] 4.3 八个模块 checkstyle:check 仍全部为 0
- [x] 4.4 mvn spotless:check 全模块通过，无格式回归

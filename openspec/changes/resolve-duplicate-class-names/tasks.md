## 1. 删除前核查（任一维度不通过则不删）

- [x] 1.1 复核 8 个拟删除类的外部 import 引用数（全部为 0）
- [x] 1.2 核查 Spring 注解：8 个类均无 @Component / @Service / @Repository / @Entity 等注解
- [x] 1.3 全库字符串级核查（Class.forName / 按类名 getBean / 配置与注解属性）：
      发现 common.message.MessageHandler 有 9 处 FQN 活跃使用（MessageHandlerScanner 8 + VirtualThreadServerFramework 1），
      **判定为活跃，移出删除清单**；其余 7 个类无 FQN 引用
- [x] 1.4 确认 common.model.Position 与 sceneserver.gameobject.base.Position 语义等价：
      两者均为 x/y/z 三个 double 的坐标类（common 版手写 getter/setter，scene 版用 @Data），判定等价，可删
- [x] 1.5 确认 common.thread.MessageHandler（ThreadedMessageHandlerAdapter 1 处 import）：
      属线程模型，保留不动

## 2. 删除冗余实现

- [ ] 2.1 删除 common/message/ 下 5 个类：MessageDeserializer、MessageSerializer、SerializerFactory、MessageDeserializerFactory、SimpleMessageHandler
- [ ] 2.2 删除 common/share/communication/MessageHandler.java
- [ ] 2.3 删除 common/model/Position.java
- [ ] 2.4 保留 common/message/MessageHandler.java（框架活跃使用，见决策 0）
- [ ] 2.5 提交为独立 commit，message 说明删除依据（四维核查结果）

## 3. 规范与工具固化

- [ ] 3.1 scripts/format-utils-shorten-fqn.py 增加同名类冲突检测：与文件已有 import 同名时跳过并报告
- [ ] 3.2 .codebuddy/rules/Java代码格式规范.md 新增「同名类：权威实现清单」与「同名类不得用简单名 import」
- [ ] 3.3 更新 CODEBUDDY.md「已知陷阱」第 2 条：从「导错包是高频错误」升级为「权威实现清单 + 已删除的冗余包」

## 4. 验证

- [ ] 4.1 mvn clean install -DskipTests 全模块编译通过
- [ ] 4.2 mvn test 全模块测试通过
- [ ] 4.3 复跑八个模块 checkstyle:check 确认仍全部为 0
- [ ] 4.4 复跑 spotless:check 确认无格式回归

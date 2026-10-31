## 1. 删除前核查（任一维度不通过则不删）

- [ ] 1.1 复核 8 个拟删除类的外部 import 引用数（预期全为 0）
- [ ] 1.2 核查 Spring 注解：确认 common.message 包 6 个类、share.communication.MessageHandler、model.Position 均无 @Component / @Service 等注解
- [ ] 1.3 全库字符串级核查：Class.forName、按类名的 getBean、配置与注解属性中是否出现这些类名
- [ ] 1.4 确认 common.model.Position 与 sceneserver.gameobject.base.Position 是否语义等价（Open Questions）
- [ ] 1.5 确认 common.thread.MessageHandler（1 处引用）是否保留

## 2. 删除冗余实现

- [ ] 2.1 整包删除 common/src/main/java/.../common/message/（6 个文件）
- [ ] 2.2 删除 common/share/communication/MessageHandler.java
- [ ] 2.3 若 1.4 判定等价，删除 common/model/Position.java
- [ ] 2.4 提交为独立 commit，message 说明删除依据（引用数与注解核查结果）

## 3. 规范与工具固化

- [ ] 3.1 scripts/format-utils-shorten-fqn.py 增加同名类冲突检测：与文件已有 import 同名时跳过并报告
- [ ] 3.2 .codebuddy/rules/Java代码格式规范.md 新增「同名类：权威实现清单」与「同名类不得用简单名 import」
- [ ] 3.3 更新 CODEBUDDY.md「已知陷阱」第 2 条：从「导错包是高频错误」升级为「权威实现清单 + 已删除的冗余包」

## 4. 验证

- [ ] 4.1 mvn clean install -DskipTests 全模块编译通过
- [ ] 4.2 mvn test 全模块测试通过
- [ ] 4.3 复跑 mvn -pl common checkstyle:check 确认 warning 仍为 0

## 5. 后续（本 change 不实施）

- [ ] 5.1 跨模块同名类（BattleState / Position / QuestManager / CacheManager / InventoryManager / BattleRoom / ReportGCMsgHandler / ServerStatusHandler）另开 change，复用 duplicate-class-name-governance spec

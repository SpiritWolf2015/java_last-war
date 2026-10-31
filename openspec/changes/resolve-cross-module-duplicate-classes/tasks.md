## 1. 删除前核查

- [ ] 1.1 复核 `centralserver.battle.BattleRoom` 的四维引用：import / Spring 与 JPA 注解 / FQN 字符串 / 同包与跨模块同包引用
      （已核查：import 0、无 Repository、无 EntityManager 引用、无同包引用）
- [ ] 1.2 确认保留侧 `centralserver.battle.model.BattleRoom` 是 `BattleManager` 实际使用的实体
- [ ] 1.3 确认 JPA 扫描包为根包（`DatabaseConfig.java:98`），两份实体确实在同一持久化单元

## 2. 处置 BattleRoom

- [ ] 2.1 删除 `central-server/src/main/java/.../centralserver/battle/BattleRoom.java`
- [ ] 2.2 为保留侧补显式 `@Entity(name = "BattleRoom")`
- [ ] 2.3 提交为独立 commit，message 说明重复实体名缺陷与核查依据

## 3. 登记其余 7 组

- [ ] 3.1 规范文档「同名类：权威实现清单」补齐 8 组：BattleState / Position / QuestManager /
      CacheManager / InventoryManager / BattleRoom / ReportGCMsgHandler / ServerStatusHandler
- [ ] 3.2 每组写明「为何共存」（显式 bean 名错开 / 语义不等价 / 各模块自用）
- [ ] 3.3 Position 显式标注「两侧语义不等价，不可互相替换」

## 4. 规则固化

- [ ] 4.1 spec 新增「JPA 实体与 Spring bean 的同名消歧」要求（本 change 的 specs 已包含）
- [ ] 4.2 规范文档写明：`@Entity` SHALL 显式 name；同名 bean SHALL 显式 bean 名

## 5. 验证

- [ ] 5.1 全模块 mvn clean install -DskipTests 编译通过
- [ ] 5.2 全模块 mvn test 通过
- [ ] 5.3 八个模块 checkstyle:check 仍全部为 0
- [ ] 5.4 （可选）all-in-one 冒烟启动，确认 EntityManagerFactory 正常构建

## 1. 删除前核查

- [x] 1.1 复核 centralserver.battle.BattleRoom 的四维引用：import 0、无 Repository、无 EntityManager 引用、无同包引用
- [x] 1.2 确认保留侧 centralserver.battle.model.BattleRoom 是 BattleManager 实际使用的实体
- [x] 1.3 确认 JPA 扫描配置：DatabaseConfig 扫根包（潜在冲突路径）；实际生效的 SQLiteDataSourceConfig 扫 8 个具体包（不含 battle 包）

## 2. 处置 BattleRoom

- [x] 2.1 删除 central-server/.../centralserver/battle/BattleRoom.java
- [x] 2.2 保留侧补显式 @Entity(name = "BattleRoom")
- [x] 2.3 提交为独立 commit

## 3. 登记其余 7 组

- [x] 3.1 规范文档「同名类：权威实现清单」新增「跨模块同名类」表，覆盖 8 组
- [x] 3.2 每组写明共存方式（显式 bean 名错开 / 语义不等价 / 各模块自用）
- [x] 3.3 Position 显式标注「两侧语义不等价，不可互相替换」

## 4. 规则固化

- [x] 4.1 spec 新增「JPA 实体与 Spring bean 的同名消歧」要求
- [x] 4.2 规范文档新增规则 32：@Entity 显式 name、同名 bean 显式 bean 名、同表同名字段不同的 @Entity 收敛为一份

## 5. 验证

- [x] 5.1 全模块 mvn clean install -DskipTests 编译通过
- [x] 5.2 全模块 mvn test 通过（scene-server 1012 + common 67 + 其余模块，BUILD SUCCESS）
- [x] 5.3 八个模块 checkstyle:check 仍全部为 0
- [x] 5.4 冒烟启动已尝试：all-in-one 因**既有**的 ServerConnectionManager 三实例注入歧义而启动失败，与本 change 无关
      （日志无 BattleRoom 相关错误）；该既有缺陷已记录进 design，建议另开 change 处理

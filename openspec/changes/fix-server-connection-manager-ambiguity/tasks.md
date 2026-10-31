## 1. 定位与修复

- [x] 1.1 全量排查 ServerConnectionManager 注入点（生产代码仅 BattleSyncAllBattleInfoService 缺 @Qualifier）
- [x] 1.2 加 @Qualifier(SceneConnectionManagerConfig.BEAN_NAME)
- [x] 1.3 补 import（Qualifier / SceneConnectionManagerConfig），按规范 2.3 三组顺序
- [x] 1.4 提交为独立 commit

## 2. 验证

- [x] 2.1 全模块 mvn clean install -DskipTests 编译通过
- [x] 2.2 全模块 mvn test 通过（1012 + 67 + 其余）
- [x] 2.3 八个模块 checkstyle:check 仍为 0
- [x] 2.4 **冒烟启动 all-in-one 成功**：Tomcat started on port 8080、Started AllInOneApplication in 34.037 seconds、ERROR 0 条，
      心跳与消息收发日志正常；未暴露新的 bean 歧义
- [x] 2.5 按后台任务精确停止冒烟进程（未批量杀 java，Nacos 未受影响）

## 3. 沉淀

- [x] 3.1 spec 新增「聚合场景下同类型多实例依赖必须按名限定」要求
- [x] 3.2 归档 change

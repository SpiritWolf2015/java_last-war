## 1. 定位与修复

- [ ] 1.1 全量排查 ServerConnectionManager 的注入点，确认缺失 @Qualifier 的位置（已排查：生产代码仅 1 处）
- [ ] 1.2 给 BattleSyncAllBattleInfoService.serverConnectionManager 加 @Qualifier(SceneConnectionManagerConfig.BEAN_NAME)
- [ ] 1.3 补 import（Qualifier / SceneConnectionManagerConfig），按规范 2.3 三组顺序放置
- [ ] 1.4 提交为独立 commit

## 2. 验证

- [ ] 2.1 全模块 mvn clean install -DskipTests 编译通过
- [ ] 2.2 全模块 mvn test 通过
- [ ] 2.3 八个模块 checkstyle:check 仍为 0
- [ ] 2.4 **冒烟启动 all-in-one**：确认 Started AllInOneApplication；若暴露新的 bean 歧义则在本 change 内一并修复并重复冒烟
- [ ] 2.5 按 PID 精确停止冒烟进程（禁止批量杀 java，避免误杀 Nacos）

## 3. 沉淀

- [ ] 3.1 spec 新增「聚合场景下同类型多实例依赖必须按名限定」要求（本 change 的 specs 已包含）
- [ ] 3.2 归档 change

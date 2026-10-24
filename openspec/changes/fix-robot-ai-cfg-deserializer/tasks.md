## 1. 补齐反序列化登记

- [ ] 1.1 `SceneServerDeserializerConfig` 增加 16417 `NotifyRobotAICfgListDeserializer`
- [ ] 1.2 `SceneServerDeserializerConfig` 增加 16419 `NotifyRobotAIPathCfgListDeserializer`
- [ ] 1.3 单测断言：16417 / 16419 在 SceneServer 反序列化注册表中存在（可用既有的反序列化器注册表扫描入口断言）

## 2. 回归

- [ ] 2.1 `mvn -pl scene-server test` 通过
- [ ] 2.2 全量 `mvn install -DskipTests` BUILD SUCCESS
- [ ] 2.3 重启 all-in-one：启动日志 SHALL NOT 再出现 16417 / 16419 的 `[CONFIG ERROR]`；
      `Load RobotAICfg: ok=609 bad=0 total=609` 与 `Load RobotAIPathCfg: ok=197 bad=0 total=197` 保持不变

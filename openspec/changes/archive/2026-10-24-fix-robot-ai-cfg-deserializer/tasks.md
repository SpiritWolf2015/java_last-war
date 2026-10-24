## 1. 补齐反序列化登记

- [x] 1.1 `SceneServerDeserializerConfig` 增加 16417 `NotifyRobotAICfgListDeserializer`
- [x] 1.2 `SceneServerDeserializerConfig` 增加 16419 `NotifyRobotAIPathCfgListDeserializer`
- [x] 1.3 单测 `SceneServerDeserializerRegistrationTest`：断言 16417 / 16419 在 SceneServer 反序列化
      登记表中存在（messageType / module / name），并额外断言登记表无重复 msgId / name

## 2. 回归

- [x] 2.1 `mvn -pl scene-server -Dtest=SceneServerDeserializerRegistrationTest test` 通过（2/2）
- [x] 2.2 全量 `mvn test` BUILD SUCCESS（common 44、scene-server 924、gate-server 2、central-server 97）；
      `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 2.3 重启 all-in-one：启动日志 SHALL NOT 再出现 16417 / 16419 的 `[CONFIG ERROR]`（实测 0 条）；
      `Load RobotAICfg: ok=609 bad=0 total=609` 与 `Load RobotAIPathCfg: ok=197 bad=0 total=197` 保持不变

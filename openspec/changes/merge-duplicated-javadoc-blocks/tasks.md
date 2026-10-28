## 1. 逐处合并

- [x] 1.1 `common/.../connection/ServerConnectionManager.java:38`：旧 4 行（连接池/心跳/重连）并入新版 13 行，
      删除重复的类职责首句；冲突处（是否为 @Component 单例）以新版为准
- [x] 1.2 `central-server/.../service/MatchmakingService.java:120`：3 行 + 6 行合并
- [x] 1.3 `common/.../handler/MessageHandlerManager.java:241`：7 行 + 6 行合并
- [x] 1.4 `scene-server/.../config/UnitConfigManager.java:472`：经核查并非重复块——前一块是 `loadHeroCfgList` 的
      Javadoc、被错放在字段 `ROBOT_HERO_EOT_MIN` 之前，后一块才是该字段的注释；
      已把方法 Javadoc **归位**到 `loadHeroCfgList` 之前（而非合并）
- [x] 1.5 `scene-server/.../damage/DamageCalculator.java:37`：9 行 + 4 行合并，保留 @Deprecated 弃用说明

## 2. 复核与验证

- [x] 2.1 逐处确认旧版每行信息的去向（并入 / 因过期丢弃并注明）
- [x] 2.2 复扫：紧邻重复 Javadoc 块 = 0
- [x] 2.3 `git diff` 只有注释行，编码与行尾未变
- [x] 2.4 `mvn -pl common -am test`、`mvn -pl central-server -am test`、`mvn -pl scene-server -am test` 通过
- [x] 2.5 全量 `mvn test` BUILD SUCCESS
- [x] 2.6 复扫紧邻重复 Javadoc 块 = 0（5 处全部处理）

## Why

日志是运行时输出，读者是排查问题的自己和跨团队工具链：日志平台 / grep / 告警规则普遍以英文关键字匹配
(`error`、`timeout`、`failed`)，中文消息既难检索也难配告警；再加上 Windows 控制台默认 GBK，
中文日志在重定向、SSH 终端、容器采集里容易变成乱码或问号。

实测当前仓库有 **216 行中文日志消息、分布在 30 个文件**（`log/logger/LOGGER` 的 trace/debug/info/warn/error，
按字符串字面量含中文统计；`System.out/err` 无中文输出）：

| 模块 | 文件数 | 主要文件（行数） |
|---|---|---|
| scene-server | 25 | `GameUnit`(22)、`GoodsUseSystem`(18)、`SkillManager`(16)、`Hero`(14)、`AttributeModificationRecord`(11)、`MoveManager`(10)、`BattleService`(9)、`HeroAttribute`(8) |
| common | 4 | `CaffeineCacheService`(21)、`SQLiteDataAccessService`(16)、`EnvironmentUtils`(4)、`DataAccessManager`(1) |
| central-server | 1 | `MatchmakingService`(1) |

典型现状：`logger.info("开始匹配: playerId={}, matchId={}", playerId, matchId);`
（`central-server/.../service/MatchmakingService.java:362`）、
`logger.debug(" 设置缓存成功: key={}, timeout={}s", key, timeoutSeconds);`
（`common/.../share/cache/impl/CaffeineCacheService.java:113`）——还有一批消息带前导空格，
翻译时顺手清掉前导空格、统一 `key={}` 风格。

本 change 是新规则 `.codebuddy/rules/Java注释与日志语言规则.md` 的第二批存量清理（日志方向），
注释方向由 `normalize-java-comments-to-chinese` 承载，两者互不重叠。

## What Changes

- 把上述 216 行中文日志消息**逐条翻译为英文**，只改消息模板的字符串字面量：
  - 占位符 `{}` 与参数顺序**保持不变**（`playerId={}, matchId={}` 不得变成 `{}, {}` 或调换顺序）
  - 沿用现有风格：首字母大写、字段用 `key={}`、不使用中文全角标点（`:`→`: ` 后接英文、去掉前导空格）
- 明确**不改**：代码逻辑、变量命名、异常类型、注释（注释归另一个 change）、proto 与配置文件。
- 抛给运维排查的异常消息（`new XxxException("中文")` 中的说明文字）按同一规则改英文；
  面向玩家的错误码文案不在本 change 范围。

## Capabilities

### New Capabilities

- `log-message-language`：运行时输出（日志框架各级别消息模板、`System.out/err` 运维输出、
  面向运维的异常消息）使用英文的约束；存量中文日志的清理范围与验收方式。

### Modified Capabilities

（无。）

## Impact

- 触及 `common`（4）、`central-server`（1）、`scene-server`（25）共 30 个 `.java` 文件，**仅日志字符串**；
  规模远小于注释方向（1822 行 / 352 文件），可一次性收敛。
- 风险与规避：
  - **占位符被破坏**：翻译 SHALL NOT 改动 `{}` 数量与顺序；完成后 SHALL 抽查含 2 个以上占位符的消息，
    确认参数个数与占位符个数一致（编译期无法发现，日志期才会错位）。
  - **测试断言依赖中文日志**：实施前 SHALL 检索 `src/test` 是否断言/匹配日志文本；
    若有，先改断言再改日志。
  - **日志量变化**：仅语言变化，日志级别与开关条件 SHALL NOT 改动。
- 行为影响：无（消息文案变更，级别与埋点位置不变）。
- 回归：`mvn -pl common test`、`mvn -pl central-server -am test`、`mvn -pl scene-server test`，
  收尾 `mvn clean install -DskipTests` + 全量 `mvn test`。
- 联调验收：启动 all-in-one，观察启动期与一场战斗的日志，确认无中文、无乱码、参数填充正确。

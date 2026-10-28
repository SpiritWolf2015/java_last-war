## Why

同一个声明前挂着**两个紧邻的 Javadoc 块**：第一个是早期写的简要版，第二个是后来补的详细版，
两者没有被合并。全库实测 **5 处**：

| 文件 | 第一个块 | 第二个块 | 所属声明 |
|---|---|---|---|
| `common/.../connection/ServerConnectionManager.java:38` | 4 行 | 13 行 | `public class ServerConnectionManager` |
| `central-server/.../service/MatchmakingService.java:120` | 3 行 | 6 行 | `handleCreateMatchTeam` |
| `common/.../handler/MessageHandlerManager.java:241` | 7 行 | 6 行 | `auditPeerOverlaps` |
| `scene-server/.../config/UnitConfigManager.java:472` | 5 行 | 50 行 | `loadNpcCfgList` |
| `scene-server/.../damage/DamageCalculator.java:37` | 9 行 | 4 行 | `@Deprecated` 方法 |

问题：Javadoc 只认**紧贴声明的那一个块**，前一个块不进 Javadoc、IDE 悬浮提示也不显示，
于是它既不生效又一直在源码里被人读到——读者会同时看到两份描述，且旧版往往是过期的
（如 `ServerConnectionManager` 旧版仍写着「提供连接池、心跳检测与断线重连功能」，
而新版已说明「不再声明为 @Component 单例」）。

本 change 由 `normalize-java-comments-to-chinese` 的遗留项 7.6 引出，属注释整理，不涉及行为。

## What Changes

- 5 处各自合并为**一个** Javadoc 块：以较新的详细版为主体，把旧版中**独有且仍有效**的信息并入，
  旧版与新版冲突处 SHALL 以新版为准（并在 tasks 里记录判断依据）。
- 只改注释文本：不改代码、不改字符串、不改 `@Deprecated` / `@since` 等注解与标签语义。
- 合并后每个声明前 SHALL 只保留一个 Javadoc 块。

## Capabilities

### New Capabilities

- `javadoc-duplicate-blocks`：同一声明前 SHALL NOT 存在紧邻的多个 Javadoc 块；
  历史遗留的重复块 SHALL 合并为一个，旧版独有信息并入新版，冲突以新版为准。

### Modified Capabilities

（无。）

## Impact

- 触及 5 个文件、5 处注释块；纯注释改动，无功能影响。
- 风险与规避：合并时 SHALL NOT 丢信息——逐处列出旧版每行的去向（并入 / 因过期丢弃并注明）；
  `@Deprecated` 方法（`DamageCalculator:37`）的合并 SHALL NOT 移除弃用说明。
- 回归：`mvn -pl common -am test`、`mvn -pl central-server -am test`、`mvn -pl scene-server -am test`，
  收尾全量 `mvn test`；复扫紧邻重复 Javadoc 块 = 0。

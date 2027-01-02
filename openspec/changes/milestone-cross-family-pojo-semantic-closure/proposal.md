# Proposal

## Why

里程碑 `milestone-cross-family-pojo-ownership` 归档后，第 17 步
`check_cross_family_pojo_access.py` 已是纯全量硬门禁（`scanned=1552 violations=0 mode=full`），
但用户实证指出 `BattleService#joinBattle`（`scene-server/.../process/BattleService.java:189-203`）
仍由 `ProcessService` 直接读写 `BattleInfo` / `BattleUserInfo` 等 `InBattlePojo`：
`existing.setNickname(...)` / `setJoinTime(...)` / `setOffline(...)` / `setReconnected(...)` /
`setOfflineTime(...)` / `getJoinTime()`，以及 `battle.getPlayerInfos()`。
清零是词法扫描的零，不是语义的零。

实测两处判据漏报（2027-01-02）：`declared_vars()` 全文件变量名覆盖 +
`FIELD_RE` 把 `return existing;` 误解析为 `type=return, var=existing`，使 `existing` 最终映射为
`return`，joinBattle 的 6 处调用全部跳过；`has_pojo_method()` 的 Lombok 字段推导正则
`[\w<>,.\[\]]+` 不含空格，推不出 `BattleInfo.playerInfos`（`Map<Long, BattleUserInfo>`），
使 `getPlayerInfos` 不在派生方法集内。按宽容推导重算，`BattleService.java` 至少 22 处跨族 pojo
接收者调用本应报 X3。此外 `Process*QueryDao` 是「pojo 作首参的一行透传」（M1-4 D2 机械替换），
dao 并不持有 pojo、不按主键定位、不返回不可变快照，与规则 4.2.3「dao 完全拥有 pojo」仍有语义差距。

## What Changes

- **修复 X3 词法判据**：变量名到类型的映射按方法 / 作用域收敛，消除 `return existing;` 型误解析；
  Lombok 访问器推导覆盖泛型字段与 boolean `isXxx` 访问器；补具名真红锁定「同名变量跨方法污染」
  与「泛型字段 getter 漏推」两类形态。判据 SHALL NOT 放宽，SHALL NOT 新增可扩充豁免清单。
- **暴露并登记真实存量**：修复后第 17 步必然真红；以只减不增基线重新登记全部真实违规
  （含 `scene-server/process/` 7 个大文件与 `joinBattle` 老玩家分支），SHALL NOT 靠改契约声明、
  移包或把文件塞进基线放行（规则 7 与第 14 步基线均不允许新增错位条目）。
- **逐批收口到 dao 具名入口**：按文件分批把跨族 pojo 调用与 `new` 异族 pojo 替换为
  `Process*QueryDao` / `Process*WriteDao` 的具名入口，含 `BattleService#joinBattle` 老玩家分支；
  每个子 change 独立跑第 17 步与定向测试、单独本地提交（不 push）。
- **dao 语义化列为后续子批**：把 `Process*QueryDao` 从「pojo 透传首参」改为按主键定位的具名
  `insert*` / `update*` / `query*` 入口与基本类型 / 不可变快照，单列后续子 change 论证，
  不在本里程碑的收口批次顺手改造。
- **BREAKING**：判据脚本返回类型 / 入口形态变化与 dao 方法签名变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「X3 判据 SHALL NOT 漏报同名变量跨方法污染与泛型字段访问器」
  Requirement 与 Scenario，并订正「X3 存量 SHALL 按批次销项」的基线形态；
  本里程碑归档时同步主 spec。

## Impact

- 门禁：`scripts/ci/check_cross_family_pojo_access.py`（第 17 步）、
  `scripts/ci/cross_family_pojo_access_allowlist.txt`（临时、只减不增、最终删除）、
  `CrossFamilyPojoAccessContractTest`、`openspec/specs/cross-family-pojo-access-gate/spec.md`；
  执行点六处：`openspec/config.yaml`、`.codebuddy/workflows/change-review.js` 的
  `cross-family-pojo` 维度、四个 agent 检查表、规则文档 `BattleSession拆分开发规则.md` 4.2.3、
  `openspec/architecture-principles.md` 检查项、`check_all.py` 第 17 步。
  第 3 步 16 条、第 4 步、第 13 步 8 条 calls=10、第 14 步、第 15/16 步 mode=full、第 18/19 步计数保持不变。
- 代码：按子批触及 `scene-server/.../process/` 与 `scene-server/.../process/dao/` 生产代码与测试夹具；
  5 个 `.proto` 与只读外部源码 `cpp_lastwar` / `unity_lastwar` 零改动。
- 架构：触及 A2（依赖方向 / DIP）、A4（单一职责）、A6（不引入 Java 自造兜底）、A9、A10；
  不改 `BattleSession`、不改三族契约声明与包路径、不改消息 ID / 线格式、不新增 Spring 注解、
  不新增业务单例、不新增并发保护 API。
- 与既有 spec 的冲突：`cross-family-pojo-access-gate` 的 S17 现写「`declared_vars` 全文件变量名
  覆盖造成的词法误报 SHALL NOT 计入」；本里程碑把该约束从「用方法名过滤压制误报」改为
  「按方法 / 作用域建变量映射后仍用方法名过滤」，属判据精确化而非放宽，SHALL 在 delta spec 中显式订正。
- 文档：纯 Java 架构门禁与收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

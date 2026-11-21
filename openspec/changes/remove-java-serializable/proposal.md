# Remove Java Serializable

## Why

`GameObject` 体系实现 `java.io.Serializable` 是纯 Java 项目自造，C++ 原件没有这个概念：
`cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:1104` 唯一的 `SerializeAsString()`
是 protobuf 消息打包发网络，游戏对象本身不落盘、不做 JDK 对象序列化。
`scene-server` / `robot-client` 全库零 `ObjectOutputStream` / `writeObject` /
`readObject` 使用点，`implements Serializable` 与 `serialVersionUID` 均无意义。

## What Changes

- 7 个类去掉 `implements Serializable`、`import java.io.Serializable` 与
  `serialVersionUID`：`GameObject`、`GameUnit`、`Hero`、`NPC`、`BattleUserInfoId`、
  `BattleRecord`（scene-server）与 `RobotClientConfig`（robot-client）。
- `common` 模块的 `<I extends Serializable>` 泛型边界与 `BaseEntity implements
  Serializable` 是 Spring Data JPA `JpaRepository<T, ID>` 的框架契约，**保留不动**。
- 修复批量改名/删字段引入的 27 条 checkstyle warning：25 个文件压缩连续空行、
  `RangeEffect.java:296` 因 `BattleMath -> BattleMathUtils` 变长而折行。
- `check_battle_no_lock.py` 白名单路径随改名同步：
  `damage/DamageCalculator.java -> damage/DamageUtils.java`（含规则文档对应条目）。

## Impact

- 纯删除，零行为变更；全库 `mvn clean test` BUILD SUCCESS，
  `python scripts/ci/check_all.py` 8 步全绿（含 spotless / checkstyle / 契约测试）。
- 结构 diff 审查按 report 模式检出 37 条 P1/P6（改名、删字段、去 implements），
  属停服更新范围，符合两层口径，不阻断。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节**不同步对应服务器知识库**。
- 无新增可观察行为，不写 delta spec。

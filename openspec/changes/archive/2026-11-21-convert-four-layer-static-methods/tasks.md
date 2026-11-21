# Tasks: Convert Four-Layer Static Methods to Instance Methods

## 1. 实施

- [x] 1.1 全库实测四层契约实现类的 `static` 方法：18 个类 59 个
      （58 `private` + 1 `public`），另 2 个包级私有漏网方法，合计 61 个。
- [x] 1.2 58 个带可见性修饰符的 helper 去掉 `static` 变实例方法。
- [x] 1.3 2 个包级私有 `static` 方法（`ServerSession.resolveInboundPeers`、
      `MapFileNavMapLoader.deriveTriBlocks`）去掉 `static`。
- [x] 1.4 新建 `GridNavMapFactory`（`InBattleService` 实例类）承接
      `GridNavMap.createDefaultBattleMap()`；删除原静态方法，20 处调用点改走实例工厂。
- [x] 1.5 `SkillRequestResolution.of/direct/invalid` 移到外层类作实例方法，
      9 处调用点去掉类名前缀。
- [x] 1.6 `A_STAR_OPTIONS` 改实例 `final` 字段并改名 `aStarOptions`（4 处引用同步）。
- [x] 1.7 `NavMapFallbackCoverageTest` 反射 receiver 改传实例。
- [x] 1.8 `ServerSessionInboundPeerTest` 改用
      `mock(ServerSession.class, CALLS_REAL_METHODS)` 调真实实例方法。
- [x] 1.9 `mvn spotless:apply` 修正新增 import 的排序。

## 2. 验证

- [x] 2.1 编译驱动排错
      `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -pl scene-server -am clean test-compile`
      — 首轮报 `SkillRequestResolution` 静态上下文错误 9 条，逐处修后退出码 0、
      BUILD SUCCESS；`clean` 必需（避免旧 Dagger 生成代码与旧 class 干扰）。
- [x] 2.2 契约测试 `mvn -pl scene-server -Dtest=BattleLayerContractTest test`
      — 退出码 0，Tests run: 40, Failures: 0, Errors: 0。
- [x] 2.3 全库编译与测试 `mvn clean test`
      — 首次报 `NavMapFallbackCoverageTest` 反射 receiver NPE 1 处，修后退出码 0、
      BUILD SUCCESS；common 93、scene-server 1148、robot-client 18、
      balance-server 14、central-server 172 等全部 0 Failures / 0 Errors。
- [x] 2.4 最终复核脚本：扫描 162 个声明四层契约的实现类，
      `static` 方法残留 **0**（`clean_java()` 剔除注释/字符串后判定）。
- [x] 2.5 完整 8 步门禁 `python scripts/ci/check_all.py`
      — 退出码 0，`===== ALL CHECKS PASSED =====`；
      编码 2364 文件 0 违规、语言 1073 文件 0 违规、战斗零锁 0 违规、
      形态门禁 `scanned=23 skipped=15 violations=0 stale=0`、
      结构 diff report 4 条 P1（不阻断）、spotless / checkstyle / 契约测试全过。
      checkstyle 曾报 2 条 `A_STAR_OPTIONS` 命名 warning，按 D4 改名后归零。

## 3. 收尾

- [x] 3.1 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节注明不同步对应服务器知识库。
- [x] 3.2 无新增可观察行为，不写 delta spec。

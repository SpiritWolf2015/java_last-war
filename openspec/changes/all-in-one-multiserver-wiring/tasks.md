## 1. 端口映射精确化（决策 1，spec S1）

- [x] 1.1 `ServerType.java`：`CENTRAL_SERVER("central", 6001)` → `60001`，与 `ServerConfig.xml` 的 `central.server.port=60001` 一致；其余 4 个枚举端口实测已一致、保持不变。
- [x] 1.2 `ServerType` 类 Javadoc 订正为职责说明：端口以 `ServerConfig.xml` 的 `Xxx.server.port` 为单一来源、由 `AllInOneMultiServerWiringTest` 锁定，供健康巡检 TCP 连接与启动日志使用。
- [x] 1.3 `CODEBUDDY.md:175` 过时端口段订正为「all-in-one 与独立部署共用同一份 `ServerConfig.xml`」的事实，删除 51001 / 6001 等废弃数字（`Java代码格式规范.md` 规则 29）。

## 2. robot 集成精确化（决策 2，spec S2）

- [x] 2.1 `AllInOneRuntimeBootstrap` 新增 `import RobotConfigApplier`、字段 `configApplier` / `robotProperties`；import 按 ASCII 分组插入。
- [x] 2.2 `start()` 把 `robotConfig.configure(new RobotClientManager(), new RobotClientProperties())` 改为 `new RobotClientProperties()` → `configApplier.apply(config, robotProperties)` → `robotConfig.configure(new RobotClientManager(), robotProperties)`，SHALL NOT 引入第二套配置入口。
- [x] 2.3 新增包级 `getRobotProperties()` 供同包门禁断言注入结果。

## 3. 空壳清理与 Javadoc 订正（决策 3，spec S3）

- [x] 3.1 `git rm` 删除零引用 `AllInOneImportConfiguration.java`（全库 Java 仅自身声明，无 import / new 引用）。
- [x] 3.2 `AllInOneRuntimeBootstrap` 类 Javadoc 删除「决策 12 骨架 + 登记缺口 / SHALL 另开 change / central 6001」整段，改为「可控门禁与真实启动链路」精确表述。
- [x] 3.3 全库 `all-in-one/src/main` SHALL NOT 残留「决策 12 / 另开 change / 骨架 + 登记缺口 / central 6001 / 空壳」及 `AllInOneImportConfiguration` 引用（由 S3 门禁锁定）。

## 4. 验收测试（决策 4，spec S1 / S2 / S3）

- [x] 4.1 新建 `all-in-one/src/test/.../bootstrap/AllInOneMultiServerWiringTest.java`：单一顶层类型，三个 `@Test` 命名 `scenarioS1` ~ `scenarioS3`，显式 for 循环、无 lambda / 方法引用 / 匿名类 / 嵌套类型；新增 Java 文件转 CRLF、UTF-8 无 BOM。
- [x] 4.2 **S1**：`ServerConfigXml().load()` 读 5 个 `Xxx.server.port`，断言与 `ServerType.getPort()` 逐一相等、5 值互异；源码 SHALL NOT 含 `"central", 6001`。
- [x] 4.3 **S2**：受控快照（`auto-start=false` + 自定义 `robot.client.*`）调 `bootstrap.start()`，断言 `getRobotProperties()` 的 `enabled` / `maxRobots` / `initialCount` / `login-server-port` 与快照一致；源码含 `configApplier.apply(config, robotProperties)`、SHALL NOT 含旧默认值形态。
- [x] 4.4 **S3**：源码断言 5 个 `start(config, mode)` 与 5 个 `close()`；空壳文件不存在、`src/main` 无残留引用；缺口措辞清零。
- [x] 4.5 **真红验证**：`ServerType` 改回 6001（S1 FAIL）、删 `configApplier.apply(...)`（S2 FAIL）、删 `((SceneRuntimeBootstrap) runtime).start(config, mode)`（S3 FAIL）；恢复后 GREEN。

## 5. 验证与提交（每个勾选须记录证据：命令、exit code、用例数、被测树 commit hash）

- [x] 5.1 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"` 后跑 `mvn -pl all-in-one -am -Dtest=AllInOneMultiServerWiringTest -Dsurefire.failIfNoSpecifiedTests=false test`（reactor 带依赖模块当前源码）。
- [x] 5.2 `python scripts/ci/check_all.py`（8 步）、`python scripts/ci/check_hotswap_shape.py --all`（由 check_all.py 第 4 步承担）。
- [x] 5.3 `openspec validate --changes`、`openspec validate --specs`、`git diff --check`。
- [x] 5.4 改动文件编码 / 行尾终检：2 个生产 Java 保持 CRLF、新增测试 Java 转 CRLF、`CODEBUDDY.md` / md 产物保持 LF、UTF-8 无 BOM；`git diff --stat` SHALL NOT 出现整文件重写；删除临时脚本与备份目录。
- [x] 5.5 `git add` + 本地 `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；change 保持活动（五项全部收口前不归档）。
- [x] 5.6 归档说明预留：无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库。

## 验证证据（2026-11-24，Java 21）

被验证树基线 HEAD=78bedcfb5ecc54c99f2353d72f135ba47772f9f4；本批 commit hash 见最终提交。

- 定向：`mvn -pl all-in-one -am -Dtest=AllInOneMultiServerWiringTest -Dsurefire.failIfNoSpecifiedTests=false test -q`
  → exit 0；surefire 报告 `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0`（S1 / S2 / S3）。
- 真红：3 个破坏点分别命中对应 scenario——
  `ServerType` 改回 `CENTRAL_SERVER("central", 6001)` → `scenarioS1_portMappingIsSingleSourced` FAIL；
  删除 `configApplier.apply(config, robotProperties);` → `scenarioS2_robotConfigIsInjectedFromXml` FAIL；
  删除 `((SceneRuntimeBootstrap) runtime).start(config, mode);` → `scenarioS3_realStartupChainAndStaleWordingCleared` FAIL。
  三次均 `mvn_exit=1`、`Tests run: 1, Failures: 1`；`python scripts/_allinone_red.py restore` 后
  `mvn -pl all-in-one -am -Dtest=AllInOneMultiServerWiringTest -Dsurefire.failIfNoSpecifiedTests=false test -q`
  → exit 0、`Tests run: 3, Failures: 0`。临时脚本 `scripts/_allinone_red.py` 与备份目录
  `scripts/_allinone_red_backup/` 已删除，`git status --short` 只剩交付物。
- `python scripts/ci/check_all.py` → exit 0，8 步 `ALL CHECKS PASSED`：
  encoding 2870 / language 1549 / battle-no-lock 662（allowlist 22 used 22）/
  hotswap-shape mode=all 1242 均 0 违规；第 5 步 structural diff mode=report files=54 compared=54
  changes=54（P1 报告，停服更新范围，`HOTSWAP_PATCH_MODE=1` 才阻断）；spotless:check、checkstyle:check、
  layer contract gate tests 全过。
- `openspec validate --changes` → exit 0，17 passed / 0 failed（含本 change）；
  `openspec validate --specs` → exit 0，110 passed / 0 failed。首轮本 change 的 requirement 正文
  >500 字符触发 WARNING，已把细目下沉到 S1 / S2 / S3、缩短正文后复跑确认消除。
- `git diff --check` → CLEAN（仅 CODEBUDDY.md 的 Git autocrlf LF→CRLF 提示，不影响提交）。
- 行尾 / 编码终检：`AllInOneRuntimeBootstrap.java` / `ServerType.java` 纯 CRLF（CR=LF），
  新增测试文件转 CRLF（CR=193 LF=193），`CODEBUDDY.md` / `ServerConfig.xml` 纯 LF、4 个 md 产物 LF，均无 BOM。

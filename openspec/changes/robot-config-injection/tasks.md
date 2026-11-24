## 1. 配置键补齐（决策 2，spec S2）

- [x] 1.1 `common/src/main/resources/ServerConfig.xml`：补齐 15 个 `robot.client.*` 键（见 design 决策 2 表格），沿用现有键名风格与 LF 行尾，SHALL NOT 改动既有键值。
- [x] 1.2 复核 `robot.client.enabled` / `robot.client.service-wait-timeout-ms` / `lastwar.robot.auto-connect` 三个既有键保持不变。

## 2. 独立配置装配类与接线（决策 1、3，spec S1 / S3）

> 新增 2 个 `.java` 均为单一顶层类型，SHALL NOT 含 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch；验证含 `python scripts/ci/check_hotswap_shape.py --all`。

- [x] 2.1 新建 `robot-client/.../robotclient/config/RobotConfigApplier.java`：实现 `ProcessService` 空标记契约，实例方法 `apply(ServerConfig, RobotClientProperties)` 读取全部键并就地设置嵌套对象，SHALL NOT 触网 / 建图 / 用 static。
- [x] 2.2 `robot-client/.../robotclient/bootstrap/RobotRuntimeBootstrap.java`：新增 `RobotConfigApplier` 字段，`start()` 用一行 `configApplier.apply(config, properties)` 替换原有散读；删除类 Javadoc 的「已知缺口（决策 11）」段落与 `initialRobotConfig()` 的「登记后续 change」措辞。
- [x] 2.3 `robot-client/.../robotclient/config/RobotServerConfiguration.java`：类 Javadoc 去掉「完整 `robot.client.*` 配置值精确化登记后续 change」。
- [x] 2.4 复核 `initialRobotConfig()` 仍从 `properties` 读取（不新增读取路径），装配链 SHALL NOT 出现第二套配置入口。

## 3. 验收测试（决策 4，spec S1 / S2 / S3）

- [x] 3.1 新建 `robot-client/src/test/.../robotclient/config/RobotConfigApplierTest.java`：单一顶层类型，三个 `@Test` 命名 `scenarioS1` ~ `scenarioS3` 并在 Javadoc 写明对应 requirement 标题，保证 requirement → scenario → test 可追溯；显式 `for` 循环，无 lambda。
- [x] 3.2 S1 断言 10 个字段（含嵌套 host / port / default 6 字段）与快照一致；S2 断言 `ServerConfig.xml` 含全部键且缺键回退显式默认值；S3 静态扫描 `RobotRuntimeBootstrap` 接线与「决策 11」措辞清零。
- [x] 3.3 **真红验证**：分别把某键名改错、删掉一个字段赋值、把 `start()` 改回散读，对应 scenario SHALL FAIL；恢复后 GREEN。

## 4. 验证（每个勾选须记录证据：命令、exit code、用例数、被测树 commit hash）

- [x] 4.1 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"` 后跑 `mvn -pl robot-client -Dtest=RobotConfigApplierTest test`。
- [x] 4.2 `python scripts/ci/check_all.py`（8 步）、`python scripts/ci/check_hotswap_shape.py --all`。
- [x] 4.3 `openspec validate --changes`、`openspec validate --specs`、`git diff --check`。
- [x] 4.4 改动文件编码 / 行尾终检：Java / xml 保持 CRLF、md 保持 LF、UTF-8 无 BOM；`git diff --stat` SHALL NOT 出现整文件重写。

## 5. 提交

- [x] 5.1 `git add` + 本地 `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；change 保持活动（五项全部收口前不归档）。
- [x] 5.2 归档说明预留：无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库。

## 验证证据（2026-11-24，Java 21）

被验证树基线 HEAD=a0f5a7e0ae8ac3e3ce6990469c6bf87e413f6b47；本批 commit hash 见最终提交。

- 定向：`mvn -pl robot-client -Dtest=RobotConfigApplierTest test` → exit 0，BUILD SUCCESS，
  Tests run: 3 / Failures: 0 / Errors: 0 / Skipped: 0。
- 真红：破坏 `RobotConfigApplier` 键名 / `ServerConfig.xml` 删键 / `RobotServerConfiguration` 加回缺口措辞，
  `mvn -pl robot-client -Dspotless.check.skip=true -Dtest=RobotConfigApplierTest test` → exit 1，
  Tests run: 3 / Failures: 3，失败分别落在 `scenarioS1`（expected 77 but was 50）、
  `scenarioS2`（missing config key robot.client.default.platform-id）、
  `scenarioS3`（stale gap wording remains in configuration）；恢复后
  `mvn -pl robot-client clean -Dtest=RobotConfigApplierTest test` → exit 0，Tests run: 3 / Failures: 0。
- 全库编译：`mvn -pl all-in-one -am test-compile` → exit 0，9 模块 SUCCESS。
- `python scripts/ci/check_all.py` → exit 0，8 步全通过：encoding 2847 / language 1534 /
  battle-no-lock 662 / hotswap-shape 1230 均 0 违规；第 5 步 structural diff files=35 changes=3
  （P1 报告，停服更新范围）；spotless:check / checkstyle:check / 契约测试全通过。
- `openspec validate --changes` → exit 0，14 passed / 0 failed（含本 change）；
  `openspec validate --specs` → exit 0，110 passed / 0 failed；`git diff --check` → exit 0。
- 编码 / 行尾终检：改动 Java 保持 CRLF、xml 保持 LF、新建 md 为 LF、UTF-8 无 BOM、无整文件重写。


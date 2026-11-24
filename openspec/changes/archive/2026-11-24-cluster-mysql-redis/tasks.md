## 1. common 依赖与两个完整实现类（决策 1）

> 新增 2 个 `.java` 均为 `src/main` 各自单一顶层类型，SHALL NOT 含 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch；验证含 `python scripts/ci/check_hotswap_shape.py --all`。

- [x] 1.1 `common/pom.xml`：补 `mysql-connector-java` 与 `jedis` 依赖（版本由 root pom 的 dependencyManagement 锁定），SHALL NOT 新增 Spring 容器注解。
- [x] 1.2 新建 `common/.../share/data/impl/MySQLDataAccessService.java`：原生 JDBC 覆盖 `DataAccessService` 全部 17 个方法，用 `jakarta.persistence` 注解做实体-表映射，连接懒获取、失败显式抛错（A4）。
- [x] 1.3 新建 `common/.../share/cache/impl/RedisCacheService.java`：Jedis 覆盖 `UnifiedCacheService` 全部 24 个方法，JSON 序列化对齐 `CaffeineCacheService`，JedisPool 懒初始化。
- [x] 1.4 两个实现类均 SHALL 提供 `ServerConfig` 构造参数与包级配置 getter，供可控门禁断言（spec S2）。

## 2. 工厂与配置类接线（决策 2、3，spec S1 / S2）

- [x] 2.1 `common/.../config/DeploymentModeFactory.java`：CLUSTER 分支返回两个实现；新增 `createDataAccess(mode, ServerConfig)` / `createCache(mode, ServerConfig)` 重载，旧签名委托到重载；类 Javadoc 去掉「集群实现登记后续 change」措辞。
- [x] 2.2 `common/.../share/config/DataAccessConfig.java`：`mysqlDataAccessService()` / `redisCacheService()` 去掉 null 占位与 TODO，构造真实实现。
- [x] 2.3 `ServerConfig.xml` 键不足时 SHALL 用显式默认值（`db.host=localhost` / `db.port=3306` / `db.name=lastwar` / `redis.host=localhost` / `redis.port=6379`），SHALL NOT 静默返回 null。

## 3. 7 处 Bootstrap 解禁与 all-in-one 持有（决策 3，spec S4）

- [x] 3.1 `login-server` / `gate-server` / `scene-server` / `central-server` / `balance-server` / `all-in-one` 的 `RuntimeBootstrap.start()`：删除 `if (mode != ALL_IN_ONE) throw ...` 分支；类 Javadoc 把「CLUSTER 形态按决策 3 显式失败」订正。
- [x] 3.2 `all-in-one/.../bootstrap/AllInOneRuntimeBootstrap.java`：`start()` 内用工厂重载按 mode 构造并持有 `DataAccessService` / `UnifiedCacheService` 字段；`autoStart=false` 时只构造不触网。
- [x] 3.3 复核全库 `src/main` SHALL NOT 残留 `"CLUSTER deployment mode ... is not implemented yet"` 字符串与「决策 3 显式失败」Javadoc。

## 4. 验收测试（决策 4，spec S1 / S2 / S3 / S4）

- [x] 4.1 订正 `common/src/test/.../config/DeploymentModeTest.java`：`clusterFailsExplicitlyWithoutSilentFallback` 改为断言 CLUSTER 返回两个实现类且非 null。
- [x] 4.2 新建 `common/src/test/.../config/ClusterModeServicesTest.java`：单一顶层类型，四个 `@Test` 命名 `scenarioS1` ~ `scenarioS4` 并在 Javadoc 写明对应 requirement 标题，保证 requirement → scenario → test 可追溯；显式 `for` 循环，无 lambda。
- [x] 4.3 **真红验证**：分别把工厂 CLUSTER 分支改回抛异常、`DataAccessConfig` 改回 null、某 Bootstrap 改回拒绝、配置键改错，对应 scenario SHALL FAIL；恢复后 GREEN。

## 5. 验证（每个勾选须记录证据：命令、exit code、用例数、被测树 commit hash）

- [x] 5.1 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"` 后跑 `mvn -pl common -Dtest=ClusterModeServicesTest,DeploymentModeTest test`。
- [x] 5.2 `python scripts/ci/check_all.py`（8 步）、`python scripts/ci/check_hotswap_shape.py --all`。
- [x] 5.3 `openspec validate --changes`、`openspec validate --specs`、`git diff --check`。
- [x] 5.4 改动文件编码 / 行尾终检：Java 保持 CRLF、md 保持 LF、UTF-8 无 BOM；`git diff --stat` SHALL NOT 出现整文件重写。

## 6. 提交

- [x] 6.1 `git add` + 本地 `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；change 保持活动（五项全部收口前不归档）。
- [x] 6.2 归档说明预留：无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库。

## 验证证据（2026-11-24，Java 21）

被验证树基线 HEAD=91f0577e1624a24878b3af83dc3000ea7362bec8；本批 commit hash 见最终提交。

- 定向：`mvn -pl common -Dtest=ClusterModeServicesTest,DeploymentModeTest test` → exit 0，
  BUILD SUCCESS，Tests run: 7 / Failures: 0 / Errors: 0 / Skipped: 0（新 4 例 + 既有 3 例）。
- 真红：破坏 DataAccessConfig null 占位 / MySQL 配置键 / 连接失败静默降级 / LoginRuntimeBootstrap 拒绝块，
  `mvn -pl common -Dspotless.check.skip=true -Dtest=ClusterModeServicesTest test` → exit 1，
  Tests run: 4 / Failures: 3 / Errors: 1，四个失败分别落在 `scenarioS1`（must not be null）、
  `scenarioS2`（jdbcUrl 回退 localhost）、`scenarioS3`（静默返回 null 导致 NPE）、
  `scenarioS4`（still rejects CLUSTER）；恢复后同命令 → exit 0，Tests run: 7 / Failures: 0。
- 全库编译：`mvn -pl all-in-one -am test-compile` → exit 0，9 模块 SUCCESS（含 robot-client / all-in-one）。
- `python scripts/ci/check_all.py` → exit 0，8 步全通过：encoding 2841 / language 1532 /
  battle-no-lock 662 / hotswap-shape 1229 均 0 违规；第 5 步 structural diff files=34 changes=2
  （P1 报告，停服更新范围）；spotless:check / checkstyle:check / 契约测试全通过。
- `openspec validate --changes` → exit 0，13 passed / 0 failed（含本 change）；
  `openspec validate --specs` → exit 0，110 passed / 0 failed；`git diff --check` → exit 0。
- 全库 `src/main` 复核：CLUSTER 拒绝字符串与「决策 3 显式失败」Javadoc 清零
  （含漏网的 `robot-client/RobotRuntimeBootstrap` 与 `AllInOneApplication`，共 7 个装配入口）。
- 编码 / 行尾终检：改动 Java 保持 CRLF、新建 md 为 LF、UTF-8 无 BOM、无整文件重写。

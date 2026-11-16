# Tasks

## 1. 契约声明（common/handler）

- [x] 1.1 【Scenario: 五个会话链类各声明恰好一个 TcpSession* 契约】
      `common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadServerFramework.java`
      声明 `implements TcpSessionController`；
      `ServerSession.java` / `ClientSession.java` / `VirtualThreadPerClientHandler.java` /
      `MessageHandlerManager.java` 各声明 `implements TcpSessionDao`；
      各补对应 `common/layer/tcpsession/` 的 import。落点：既有 `common/handler` 包（design 决策 1）。
- [x] 1.2 【Scenario: 会话链类不与其它作用域契约混用】静态核对 5 个类未同时实现
      `Process*` / `InBattle*` 契约、每个恰好一个 `TcpSession*`；由
      `CommonLayerContractTest.everyImplementationDeclaresExactlyOneContract` /
      `scopesAreNotMixed` 覆盖（关联 requirement「恰好声明一个契约」第 2 个 scenario）。

## 2. 门禁（common/layer）

- [x] 2.1 【Scenario: 契约覆盖断言常态化生效】
      `common/src/test/java/com/gzc/just/play/last/war/common/layer/CommonLayerContractTest.java`：
      移除 `@Disabled` 注解、启用 `tcpSessionClassesShallDeclareContract`；更新其 Javadoc
      （从「已知违规·待裁定」改为正式门禁），测试方法名保留并在注释带
      `【Scenario: 五个会话链类各声明恰好一个 TcpSession* 契约】` 引用。落点：既有 `common/layer` 门禁文件。
- [x] 2.2 【Scenario: 删除任一会话链类的契约声明后门禁变红】（门禁盲区修复）
      同文件新增 `tcpSessionChainShallDeclareContractEvenWhenNotInImplementations`：
      显式枚举 5 个会话链类（不依赖 `IMPLEMENTATIONS = 扫描类 ∩ 已声明契约`），
      断言每个 `TcpSession*` 契约计数恰为 1；方法注释带该 scenario 引用。
      **语义锁验红（必须留证，config.yaml tasks rules）**：临时从 `ServerSession` 移除
      `implements TcpSessionDao` → `mvn -pl common -Dtest=CommonLayerContractTest test` SHALL 失败
      （`MultipleFailuresError` 或 `AssertionFailedError`）；恢复后 SHALL 通过。
      记录验红前后的命令 / exit code / 用例数。
- [x] 2.3 【Scenario: 层次分配满足单向依赖门禁】
      由既有 `CommonLayerContractTest.dependenciesAreOneWay` 覆盖（contractsAreEmptyMarkers /
      everyImplementationDeclaresExactlyOneContract / scopesAreNotMixed / dependenciesAreOneWay 四项）；
      design 决策 1 已按门禁 `assertNotUpperLayer` 实际口径实证该分配全绿，实施后由
      `mvn -pl common -Dtest=CommonLayerContractTest test` 确认。

## 3. 验证与提交

- [x] 3.1 定向门禁：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -pl common -Dtest=CommonLayerContractTest test`；
      勾选时记录：命令、exit code、`Tests run`（含 skipped=0）、测试树 commit hash。
- [x] 3.2 全量回归：`mvn clean test` 与 `mvn clean install -DskipTests`（10 模块 BUILD SUCCESS）；
      与 3.1 基于同一 commit；勾选时记录 exit code 与 commit hash。
- [x] 3.3 `openspec validate add-tcpsession-layer-contracts --type change --strict`、
      `openspec validate --changes`、`git diff --check`；
      勾选时记录各自 exit code。
- [ ] 3.4 单独本地 `git commit`（不 push）；记录 commit hash，确认无 `git push`。

## 追溯链核对（config.yaml A/B/C）

- Requirement「TCP 会话链类 SHALL 恰好声明一个 TcpSession* 层次契约」
  → Scenario 1「五个会话链类各声明恰好一个」→ 任务 1.1 / 2.1（方法注释带引用）
  → Scenario 2「不与其它作用域契约混用」→ 任务 1.2 → `scopesAreNotMixed`
- Requirement「TCP 会话链层次依赖 SHALL 单向」
  → Scenario「层次分配满足单向依赖门禁」→ 任务 2.3 → `dependenciesAreOneWay`
- Requirement「静态门禁 SHALL 拦截应声明未声明契约的会话链类」
  → Scenario「删除任一会话链类的契约声明后门禁变红」→ 任务 2.2（含验红方式）
  → Scenario「契约覆盖断言常态化生效」→ 任务 2.1


## 验证证据（本批，基于 HEAD `1b606546` 的工作区，提交前实测）

- **语义锁验红（任务 2.2）**：临时从 `ServerSession` 移除 `implements TcpSessionDao`
  **与** `import TcpSessionDao`（仅删 implements 会被 spotless 未使用 import 先拦下，跑到不了断言，
  故按真实「契约声明被误删」形态一并删 import）→
  `mvn -pl common -Dtest=CommonLayerContractTest test`：`RED2_EXIT=1`、
  `Tests run: 6, Failures: 2, Errors: 0, Skipped: 0`，两条新断言均失败：
  `tcpSessionChainShallDeclareContractEvenWhenNotInImplementations`（blind-spot guard）与
  `tcpSessionClassesShallDeclareContract`（declares exactly 1）。恢复文件后 `GREEN_EXIT=0`、
  `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS。**红→绿均留证，断言对旧行为不误过**。
- **定向门禁（任务 3.1）**：`mvn -pl common -Dtest=CommonLayerContractTest test` → exit 0，
  `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`（skipped=0 证明原 `@Disabled` 已启用）。
- **全量回归（任务 3.2）**：`mvn clean test` 10 模块 BUILD SUCCESS（exit 0）、
  `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS（exit 0）；与定向测试同一工作区/同一 HEAD `1b606546`。
- **校验（任务 3.3）**：`openspec validate add-tcpsession-layer-contracts --type change --strict` valid（exit 0）、
  `openspec validate --changes` **16 passed / 0 failed**（exit 0，含本新 change）、
  `git diff --check`（exit 0）。
- **5 生产类 + 1 门禁测试全 CRLF**；`mvn spotless:apply` 统一 import 排序后 `spotless:check` 通过。
- **任务 3.4（提交）**：本批 `git commit`（不 push），commit hash 见提交结果；3.4 保持未勾选
  （「确认文档改动已提交」为提交后状态，按项目惯例不预勾）。

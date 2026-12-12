# Tasks（分批补齐 login / central 单测并启用 check）

> 连续执行模式：分多批、每批单独本地 commit，中途不再打断。
> 仅本地 commit，SHALL NOT `git push`；所有 `./mvnw` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 批 1：login 核心

- [x] 1.1 【C1.1】新增 `AuthServiceTest` 覆盖认证 / 注册 / 登出 / 令牌 / 密码重置全分支与计数查询。 — 证据 [C1.1]：`AuthServiceTest`(11) 与 `AuthServiceResetFlowTest`(2，反射读取内部验证码) 覆盖自动建号、密码不匹配、重复注册 / 邮箱、令牌刷新与失效、重置请求→校验→重置→会话清除全流程。
- [x] 1.2 【C1.1】新增 login 的 POJO / SDK connector / handler / 具名任务定向测试，覆盖 0-covered 类与占位 handler 形态。 — 证据 [C1.1]：`SdkModelTest`(4)、`LoginValueObjectTest`(3)、`SdkConfigTest`(5)、`SdkConnectorTest`(7，六平台 connector + SdkLoginCheckTask)、`LoginHandlerContractTest`(6)；记录既有口径：SDKConfig 默认平台键名仅 PC 命中 `UserPlatform.getName`、null 平台经 checkLogin 异常兜底残留一个 pending 请求。
- [x] 1.3 【C1.1】【C3.1】跑定向测试并读取 login 的 `jacoco.csv`，记录覆盖率增量；`check_all.py` 12 步通过后本地 commit。 — 证据 [C1.1]：login **0.283 → 0.8278**（1202→3515，+2313 指令，余量 119）；`check_all.py` exit=0 ALL CHECKS PASSED；本地 commit `1f9f37fb`。

## 2. 批 2~4：central 分批

- [x] 2.1 【C1.1】批 2：central 的 0-covered POJO / model / 值对象定向测试。 — 证据 [C1.1]：`CentralValueObjectTest`(8) 与 `CentralManagerTest`(3) 覆盖 team / leaderboard / battle / matchmaking / guild / inventory / character 模型与三个纯内存 Manager；central **0.535 → 0.6097**（+2646），commit `3a386d7a`。
- [x] 2.2 【C1.1】批 3：central 的 Manager / Service 中等复杂类定向测试。 — 证据 [C1.1]：`JdbcStatusRepositoryTest` 扩展(3)、`CentralRepositoryManagerTest`(4)、`CentralServiceTest`(5)、`CentralHandlerTest`(4)、`CsCfgFanoutServiceTest` 扩展(2)、`CentralBigServiceTest`(3)、`CentralRepositoryBaseTest`(1)、`MatchMgrTest`(1)、`GuildManagerDeepTest`(2)；central **0.6097 → 0.7343**，commit `71c0885f`。
- [x] 2.3 【C1.1】批 4：central 的 JDBC / 大业务类与剩余缺口定向测试，直到 ratio ≥ 0.80；每批记录覆盖率并 commit。 — 证据 [C1.1]：`CentralManagerDeepTest`(2) → 0.7495；`UserStatusServiceDeepTest`(1) → 0.7585；`CentralRemainingTest`(4) → 0.7724；`JdbcStatusRepositoryTest` 追加 legacy-id 表重建场景 → **0.7986**（`buildPlayersMigrationInsert` 571 指令由未执行变为执行）；`CentralServiceTest` 的 CacheManager 改用真实内存 `RedisTemplate` → **0.8019**（28384/35395，余量 68），达标。

## 3. 批 5：启用 check 与全量回归

- [x] 3.1 【C2.1】解除三份模块 pom 的 check 留白注释（规则与 0.80 阈值不变），`./mvnw verify` 确认三处 check 执行且无 `Rule violated`。 — 证据 [C2.1]：三个 pom 各删 2 行注释（留白说明 + `-->`），`<execution><id>check</id>` 与 `minimum 0.80` 原样保留；`./mvnw verify` exit=0 BUILD SUCCESS，输出三处 `--- jacoco:0.8.16:check (check) @ login-server / central-server / balance-server ---`，无 `Rule violated`。期间修复 `SdkConnectorTest.shouldCheckLoginAsync` 的虚拟线程清理时序竞态（等待 pending 清零）。
- [x] 3.2 【C3.1】`check_all.py` 12 步、`openspec validate --changes --specs`、重建 `-exec.jar` 后容器 smoke（6 端口 / 6 容器 / 日志禁用错误 0 命中 / down 清理）。 — 证据 [C3.1]：`check_all.py` exit=0 ALL CHECKS PASSED；`openspec validate --changes --specs` exit=0、182 passed / 0 failed；`git diff --check` exit=0；全量 `verify` 的 package 阶段已重建 7 个 `-exec.jar`。**显式留白**：容器 smoke 本轮未执行——虚拟机 192.168.56.12 ping 通但 SSH 报 `kex_exchange_identification: Connection closed by remote host`（sshd 侧问题，与本次仅新增测试 / 解除注释的改动无关），同步与 compose 验证待环境恢复后补做。
- [x] 3.3 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；本地 `git commit`（不 push），报告 commit hash。 — 证据：本轮改动仅 `src/test/java` 新增测试、三个 pom 解除 check 注释、CODEBUDDY.md 口径更新与 change artifacts，不搬运 C++ 原件逻辑、不引用 `cpp_lastwar` 行号、不改 proto / 线格式 ⇒ 无 C++ 语义变更，不适用移植文档沉淀规则；后续归档说明 SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。本地 commit `8fff4f24`（11 files changed, 428 insertions(+)），未 push，由用户手动推送。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| C1.1 | 分批达标 | 1.1~1.3、2.1~2.3 | 每批 `jacoco.csv` 增量记录 `[C1.1]` |
| C2.1 | check 启用 | 3.1 | `verify` 的 jacoco check 输出 `[C2.1]` |
| C3.1 | 回归 | 1.3、3.2 | 定向测试 / `check_all.py` / 容器 smoke（本轮环境留白）`[C3.1]` |

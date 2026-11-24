## Why

归档 change `2026-11-22-remove-spring-boot` 的 `design.md §15.6` 明确把「运行时装配接线」留后续 change：
7 个手写 `main()` 目前只完成「读 `ServerConfig.xml` → 解析部署形态 → 注册命名 shutdown hook 打日志」，
完整对象图构建、进程级依赖的显式装配与注入、Netty TCP bind、Nacos 注册、各子服务启动、
显式 init/close 生命周期回调、可执行 jar 打包均未接线。主 spec `startup-configuration` 的 S3
要求主入口完成「读取配置 → 构建装配图 → 启动 → 关闭」全链路，当前 `StartupWithoutSpringTest`
以 classpath 断言替代运行时拉起，属于归档时用户裁定的过渡态（决策 15.1 Q3）。本 change 补齐终态启动链路。

开工前全库实测范围：6 个 `ProcessGraphEntry.initializeGraph()` 仍是 `@PostConstruct`、无容器触发；
116 个 `*Configuration` 显式工厂方法只剩 `new Xxx()`、无人调用、字段无注入；
52 处 `@PostConstruct` / `@PreDestroy`（53 文件）依赖已不存在的容器回调；
7 个 Netty server 子类 + 基类 `VirtualThreadNettyServer` 的 8 个配置字段原靠 `@Value` 注入、剥离后为默认 0/null；
28 个配置类、all-in-one 编排层（`ServerDependencyGraph` / `ServerStateManager` / `ServerHealthChecker`）均在但无人驱动；
`spring-boot-maven-plugin` 已删、可执行 jar 打包缺失。`CLUSTER` 按决策 3 显式失败，MySQL/Redis 实现另开 change。

用户裁定（2026-11-22）：① 拆子批、本轮只做 login-server 纵向试点，作为其余 5 服的模板；
② 验收走可控门禁（不真连 Nacos、不真 bind TCP 端口），真实运行时冒烟留人工；
③ 可执行 jar 打包纳入本 change（后续子批），`CLUSTER` 集群形态不纳入。

## What Changes

- **启动链路补齐**：手写 `main()` 由「读配置 → 解析形态 → 命名 hook」升级为
  「读配置 → 显式构造进程级依赖 → 构建编译期装配图 → 显式 init 回调 → 网络监听 → shutdown 逆序 close」全链路。
- **生命周期收敛**：`jakarta.annotation` 的 `@PostConstruct` / `@PreDestroy` 回调改为启动壳显式调用，
  SHALL NOT 保留对容器销毁事件的隐式依赖（15.6 遗留项）。
- **配置注入显式化**：Netty 端口 / host / 线程数 / Nacos 参数从 `ServerConfig.xml` 一次性读出并显式注入，
  SHALL NOT 出现「配置已读但字段仍为默认 0/null」的空壳装配。
- **装配入口唯一**：每个模块由单一显式启动壳装配入口驱动，SHALL NOT 出现第二套容器入口或静态反查。
- **打包补齐**（后续子批）：补回可执行 jar 打包方式，替代已删除的 `spring-boot-maven-plugin`。
- **不做**：`CLUSTER` 的 MySQL + Redis 实现（维持决策 3 显式失败，另开 change）；
  `BattleMessageContext` / `BattlePlayer` 构造器时间源参数化（归档 change 另一后续项）；push。

## Capabilities

### Modified Capabilities

- `startup-configuration`：把 S3「无 Spring 容器启动」从 classpath 断言过渡态升级为
  真实全链路启动；新增「运行时装配接线」的可观测验收（启动顺序、显式生命周期、可控网络开关）。

## Impact

- **架构原则**：触碰 A2（业务单例由编译期 DI 图持有、无 Spring 容器、配置构造期从 XML 注入）、
  A3（异步仍走 `VirtualExecutors`）、A4（Nacos-only，不因接线加静态兜底或降级）、
  A10（新增/修改 Java 文件一文件一主体；本 change 含新增方法/字段，属 P1 结构变更，
  按 `JVM热更友好编码规范.md` §3.2 仅停服更新允许，patch 发布前须由 diff 审查阻断）。
  A1 / A5 / A6 / A7 / A8 / A9 不触碰：战斗逻辑、路由归属、移植语义、ID 与线格式、只读外部源码均无变化。
- **显式偏离**：无。本 change 是归档 change 已登记的后续项，方向与 `openspec/config.yaml` 的
  design rules（「lifecycle is explicit init()/close() called by a hand-written main()」）一致。
- **代码**：预计 6 个子批；本轮（子批 1）约 15~20 个文件，集中在 `login-server` 与 `common`
  的最小装配支撑点。其余 5 服、all-in-one 编排、jar 打包留后续子批。
- **门禁**：`mvn clean test`（全模块）、`python scripts/ci/check_all.py`（8 步）、
  `check_hotswap_shape.py --all`、`openspec validate --changes/--specs`、`git diff --check`；
  新增验收测试须按 config.yaml rules.tasks 给出真红验证。
- **C++ 语义**：无变更，纯 Java 工程化改造；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **提交**：每子批单独本地 commit（不 push），change 保持活动，全部子批完成后才同步主 spec 并归档。

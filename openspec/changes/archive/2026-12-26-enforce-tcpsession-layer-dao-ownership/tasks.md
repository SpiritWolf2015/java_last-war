# Tasks

## 0. 实施前实证复核

- [x] 0.1 实测 TcpSession* 现有 4 个实现类（1 / 0 / 3 / 0）、controller 越层调用 dao 的
  全部落点、10 个命令的 `ServerFrameworkStateSink` 通道、`MessageContext` 只被 2 个 dao 使用。
- [x] 0.2 复核 `scope_of()` / `SESSION_MARKERS`、契约作用域 `adapter` 基线、
  第 13 步 `calls=10`、第 14 步 `refs=155`、第 4 步 283 点、
  `BUSINESS_SUFFIXES` 与 `CommonLayerContractTest` 类型级单向，记录到 design.md Context。

## 1. 建门禁与执行点

- [x] 1.1 新增 `scripts/ci/check_tcpsession_layer_access.py`（T1 调用级单向 / T2 pojo 所有权 /
  T3 pojo 贫血 / T4 dao 语句式 CRUD 入口），含 `--self-test` 具名真红；
  新增 `scripts/ci/tcpsession_layer_access_allowlist.txt` 只减不增基线。
- [x] 1.2 接入 `scripts/ci/check_all.py` 第 16 步（15 步扩为 16 步），
  记录实测存量违规并登记基线；`git status` 确认未触碰 5 个 `.proto`。
- [x] 1.3 新增 `TcpSessionLayerAccessContractTest` 源码语义锁，逐项锁定判据与基线形态，
  含「删掉判据 / 回添违规」真红验证；同步既有语义锁的 `/15` → `/16` 断言。
- [x] 1.4 执行点注入：`openspec/config.yaml` context / design / tasks rules、
  `.codebuddy/workflows/change-review.js` 维度、四个 agent 检查表、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2、
  `openspec/architecture-principles.md` 检查项；每处 SHALL 有可执行判据对应。
- [x] 1.5 验证：`python scripts/ci/check_all.py` 全 16 步 exit=0、
  `./mvnw -q -pl common -Dtest=TcpSessionLayerAccessContractTest test`、单独本地 commit（未 push）。

## 2. 建立分层、搬迁状态并销项

- [x] 2.1 在 `common/handler/session/` 新建 `SessionLifecycleService`（service）、
  `SessionTable`（dao，语句式入口）、`SessionRecord` / `SessionMessage`（pojo，Lombok 贫血）；
  `VirtualThreadServerFramework` 收敛为纯 controller facade，10 个命令改传 service；
  `MessageContext` 迁入 session 包并声明 pojo，更新 2 个 dao 的引用。
- [x] 2.2 逐批销基线至零；删除基线文件并把判据转纯全量硬门禁
  （无基线读取 / 无销项分支），同步语义锁与执行点口径；每批单独本地 commit（未 push）。

## 3. 回归、同步主 spec 与归档

- [x] 3.1 最终回归：全 16 步 exit=0、`./mvnw -q test` 全库测试、
  `openspec validate enforce-tcpsession-layer-dao-ownership --strict`、
  `git status --short` 确认未触碰 5 个 `.proto` 与只读外部源码；记录证据后本地 commit（未 push）。
- [x] 3.2 按 `openspec-sync-specs` 同步 `tcp-session-layer-contract` delta 到主 spec，
  `openspec validate --specs` 通过。
- [x] 3.3 归档说明注明「纯 Java 架构门禁与分层收尾，无 C++ 语义变更，
  不同步对应服务器知识库」与「新增层 / pojo 方法由 Lombok 生成属 P1 / P6 结构变更，
  发布走停服更新、不作 hotfix patch」；change 目录移至
  `openspec/changes/archive/<date>-enforce-tcpsession-layer-dao-ownership/`，
  本地 commit 后报告 hash（未 push）。

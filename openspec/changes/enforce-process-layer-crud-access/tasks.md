# Tasks

## 0. 实施前实证复核

- [x] 0.1 实测 151 个 Process* 实现类（9 / 81 / 48 / 13）、48 处 controller→dao 装配期引用、
  22 处 service→pojo 引用、2 个 pojo 手写方法、dao 具名 CRUD 入口分布，记录到 design.md Context。
- [x] 0.2 复核既有进程级单向判据（类型级 `dependenciesAreOneWay`）、J6/J7 只认
  `InBattleEntity`、`ASSEMBLY_FILE_MARKERS` 豁免，裁定 D1 装配期例外与 D2 访问口径。

## 1. 建门禁与语义锁

- [x] 1.1 新增 `scripts/ci/check_process_layer_access.py`（P1 调用级单向 / P2 pojo 状态变更 /
  P3 pojo 贫血 / P4 dao 函数式参数），含 `--self-test` 具名真红；
  新增 `scripts/ci/process_layer_access_allowlist.txt` 只减不增基线（存量销项至零后删除）。
- [x] 1.2 接入 `scripts/ci/check_all.py` 第 15 步（14 步扩为 15 步），
  记录实测存量违规并登记基线；`git status` 确认未触碰 5 个 `.proto`。
- [x] 1.3 新增 `ProcessLayerAccessContractTest` 源码语义锁，逐项锁定判据与基线形态，
  含「删掉判据 / 回添违规」真红验证。
- [x] 1.4 执行点注入：`openspec/config.yaml` context / design / tasks rules、
  `.codebuddy/workflows/change-review.js` 维度、四个 agent 检查表、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2、
  `openspec/architecture-principles.md` 检查项；每处 SHALL 有可执行判据对应。
- [x] 1.5 验证：`python scripts/ci/check_all.py` 全 15 步 exit=0、
  `./mvnw -q -Dtest=ProcessLayerAccessContractTest test`、单独本地 commit（未 push）。

## 2. 逐批改造存量访问点并销项

- [x] 2.1 按模块分批把 controller/service 直接 POJO 状态变更收口到 dao 具名 CRUD 入口，
  pojo Lombok 化贫血；每批同步销基线、跑第 15 步与定向测试、单独本地 commit（未 push）。
- [x] 2.2 基线清零后把判据转为纯全量硬门禁（无基线读取 / 无销项分支），
  删除基线文件并由语义锁锁定新形态。

## 3. 回归、同步主 spec 与归档

- [ ] 3.1 最终回归：全 15 步 exit=0、`./mvnw -q test` 全库测试、
  `openspec validate enforce-process-layer-crud-access --strict`、
  `git status --short` 确认未触碰 5 个 `.proto` 与只读外部源码；记录证据后本地 commit（未 push）。
- [ ] 3.2 按 `openspec-sync-specs` 同步 `process-layer-contract` delta 到主 spec，
  `openspec validate --specs` 通过。
- [ ] 3.3 归档说明注明「纯 Java 架构门禁与 CI 判据收尾，无 C++ 语义变更，
  不同步对应服务器知识库」与「pojo 方法删除属 P1 结构变更，发布走停服更新、
  不作 hotfix patch」；change 目录移至 `openspec/changes/archive/<date>-enforce-process-layer-crud-access/`，
  本地 commit 后报告 hash（未 push）。

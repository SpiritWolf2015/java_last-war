> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（默认 JDK 11 无法编译本工程）。

## 1. 全库实测

- [x] 1.1 实测 `integration-test/` 为空壳（只有 pom，无 Java 源文件 / 测试代码）；全库 26 个 `integration-test` 引用逐一分类（必改 / 留档 / 字符串字面量 / 未跟踪 IDE 文件）；确认其它模块 pom 无依赖。
- [x] 1.2 实测项目目标态口径：技术栈版本、`ServerConfig.xml` 配置键与端口、`-exec.jar` 产物、`--mode` 启动、原生 Nacos、测试分布（1518 用例 / 300 类）、部署脚本现状、文档过时面统计。

## 2. 删除模块与联动引用

- [x] 2.1 `git rm -r integration-test/`（含未跟踪的空 `src/` 与 `target/`）、根 `pom.xml` 删 `<module>integration-test</module>`。
- [x] 2.2 3 个门禁测试的 `MODULES` 数组删除该模块；`git rm scripts/cmd/run-integration-tests.bat`；`start-all.bat` 删提示行；4 个历史 python 脚本模块清单与 `organize_project.py` 的脚本引用同步删除。
- [x] 2.3 复核：Java 生产侧零残留（仅留档文档、知识库、字符串字面量与「已删除」说明）；10 个改动文件保持纯 CRLF、无 BOM、末尾换行状态不变。

## 3. README.md 完整重写

- [x] 3.1 按目标态重写：技术栈、8 模块、JDK 21 / Nacos 前置、编译与 `--mode` 启动、主类与端口表、XML 配置、架构 / 线格式 / 线程模型 / 消息分发、测试与 `check_all.py` 门禁、已知问题、相关文档。
- [x] 3.2 去掉全部 Spring Boot 正面描述（保留 4 处正确的否定式说明）；写回转回原 CRLF 行尾，UTF-8 无 BOM、末尾单换行。

## 4. docs 文档更新（用户裁定「全部过时文档」）

- [x] 4.1 顶层 7 个 docs + `all-in-one` 6 个 + `nacos/NACOS_INTEGRATION.md` 共 14 个文档：文首统一插入「2026-11-25 现状说明」（含目标态口径与旧→新换算），按原 CRLF 写回。
- [x] 4.2 删除 4 个文档模块树里的 `integration-test` 条目；订正 23 处关键过时串（Spring Boot 版本号、`--spring.profiles.active`、旧 jar 名等）；历史正文只增不改。
- [x] 4.3 复核 14 个文档全部 `CR == LF`、无 BOM；模块树条目清零；`git diff --check` CLEAN；临时脚本删除。

## 5. CODEBUDDY.md 与格式规范订正

- [x] 5.1 `CODEBUDDY.md` 9 处：模块 8 个、测试分布实测、删空壳说明、balance 7001、已知陷阱 1/3/5、A1-A10、spec/archive 数量、历史文档留档说明。
- [x] 5.2 `.codebuddy/rules/Java代码格式规范.md` 2 处：适用范围删模块、源文件数 1555。
- [x] 5.3 两文件保持 LF、无 BOM；临时脚本删除。

## 6. 回归与收尾

- [x] 6.1 `mvn clean install -DskipTests` 与 `mvn clean test` 全量 → exit 0（8 模块 reactor）。
- [x] 6.2 `python scripts/ci/check_all.py` 8 步 + `openspec validate --changes` / `--specs` + `git diff --check` → 全部通过。
- [x] 6.3 本地 `git commit`（不 push），change 保持活动，待用户 push 后由用户要求归档。

## 验证证据（2026-11-25，Java 21）

被验证树基线 HEAD=d4476eee（归档 `resolve-heartbeat-delegate-name-collision` 后、用户已 push）；本批 commit hash 见最终提交报告。

- 模块删除：`git ls-files integration-test` 仅 `pom.xml`；reactor 由 9 → 8。
- 文档行尾：README 与 14 个 docs 均纯 CRLF；CODEBUDDY / 格式规范 / change 产物均纯 LF；全部 UTF-8 无 BOM。
- 历史留档：`docs/cppToJava/phase4/*`、`MIGRATION_*`、`openspec/changes/archive/`、cppToJava 知识库未改动；`BattleStateIntegrationTest` 字符串字面量未改动；`.idea/` 未跟踪、未改动。
- **无 C++ 语义变更，不同步对应服务器知识库**（按 `移植文档沉淀规则.md` 第 4 节；不派 `doc-syncer`）。

### 回归结果（2026-11-25 全部完成）

- `mvn clean install -DskipTests -q` → exit 0（8 模块 reactor，`[install] OK`）。
- `mvn clean test -q` → exit 0；全量 surefire **1518 tests / 0 failures / 0 errors / 0 skipped**（300 报告文件）。
- `python scripts/ci/check_all.py`：8 步 ALL CHECKS PASSED（编码 0 / 语言 0 / 战斗零锁 0 / 热更形态 --all 0 / 结构 diff report / spotless / checkstyle / 契约测试全过）。
- `openspec validate --changes` 9 passed / 0 failed（`skip_specs` 正确识别）；`--specs` 118 passed / 0 failed；`git diff --check` CLEAN。
- 临时批量脚本 `_doc_sync_20261125.py` / `_codebuddy_sync_20261125.py` 均已删除，工作区仅交付物。
- 归档与提交：本 change 为 `skip_specs: true`，归档不产生主 spec；本地 commit hash 见最终提交报告，**未 push，由用户手动 push**；归档待用户 push 后明确要求。

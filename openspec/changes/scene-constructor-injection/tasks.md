## 1. 45 个类去字段 `@Inject` 与双构造（决策 1，spec S1）

> 45 个类均不新增顶层类型，只改构造形态；新增 / 改造文件均维持一文件一主体，SHALL NOT 含 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch；验证含 `python scripts/ci/check_hotswap_shape.py --all`。

- [x] 1.1 45 个类移除 `import javax.inject.Inject` 与字段级 `@Inject`，保留 / 新增 `public Xxx()` 无参构造（兼容 `src/test` 反射注入），新增 `public Xxx(依赖...)` 带参构造显式赋值非 final 字段；字段 SHALL NOT 改 `final`。
- [x] 1.2 新增带参构造 SHALL NOT 标 `@Inject`（这些进程级对象由显式工厂构造、不进 Dagger 图）；35 处构造器 `@Inject`（战斗级对象）SHALL 保持不变。
- [x] 1.3 试点 `AskSelectHeroHandler` 先行编译验证，再批量改造其余 44 个类；`mvn -pl scene-server spotless:apply` + `mvn -pl scene-server -am compile -DskipTests` 通过。

## 2. 5 个工厂按依赖传参（决策 2，spec S2）

- [x] 2.1 `SceneServiceConfiguration` / `SceneMiscConfiguration` / `SceneRuntimeConfiguration` / `SceneConfigManagerConfiguration` / `SceneHandlerConfiguration` 约 45 个工厂方法：把 `new Xxx()` 改为 `new Xxx(依赖...)`，依赖以方法参数传入，自动补缺失 import。
- [x] 2.2 45 个类 SHALL NOT 在工厂中以无参 `new` 构造；仅 3 个无依赖 handler（`finishBattleResponseHandler` / `notifySsGameSwitchHandler` / `gsToSsHeartbeatHandler`）保持无参工厂调用。

## 3. 装配入口与配置值精确注入（决策 2、3，spec S2 / S3）

- [x] 3.1 `SceneProcessConfig` 保留无参构造（默认 0），新增 `public SceneProcessConfig(long miniBattleObjNum)`。
- [x] 3.2 `SceneRuntimeBootstrap.start()` 用 `configXml.longConfig(config, "lastwar.battle.mini-battle-obj-num", 112L)` 读值并 `new SceneProcessConfig(miniBattleObjNum)`；按拓扑顺序构造进程级依赖、handlers 与 `ProcessGraphEntry` 复用同一实例、`gateServerHandler` 复用。

## 4. Javadoc 措辞订正（决策 4，spec S2）

- [x] 4.1 5 个 `Scene*Configuration` 与 `SceneRuntimeBootstrap` 的 6 处 Javadoc：「决策 10 / 字段 `@Inject` 无注入来源 / 登记后续 change 补构造注入」SHALL 订正为现状说明（`Java代码格式规范.md` 规则 29）。
- [x] 4.2 全库 `scene-server/src/main/java` 中 `决策 10` / `无注入来源` / `登记后续 change 补构造注入` 残留计数 SHALL 为 0。

## 5. 验收测试（决策 5，spec S1 / S2 / S3）

- [x] 5.1 新建 `scene-server/src/test/.../config/SceneConstructorInjectionTest.java`：单一顶层类型，三个 `@Test` 命名 `scenarioS1` ~ `scenarioS3`，Javadoc 写明对应 requirement 标题，保证 requirement → scenario → test 可追溯；显式 for 循环，无 lambda / 方法引用。
- [x] 5.2 **S1**：`countFieldInject` 跳过构造器 `@Inject`，断言全库字段型 `@Inject` 为 0；45 个类（`INJECTED_CLASSES`）各含无参与带参构造器、无字段 `@Inject`。
- [x] 5.3 **S2**：正则断言 45 个类 SHALL NOT 在工厂中无参 `new`；`SceneRuntimeBootstrap` 精确注入 `miniBattleObjNum`、复用 `gateServerHandler`、仅 3 个无依赖 handler 保持无参调用；缺口措辞清零。
- [x] 5.4 **S3**：`SceneProcessConfig(112L)` 精确返回 112、无参返回 0；`skillConfigManager(codec)` / `askSelectHeroHandler(enhanced)` / `battleService(...)` 产出对象经反射断言持有传入的真实依赖（Mockito mock）。
- [x] 5.5 **真红验证**：分别给某个类恢复字段 `@Inject`（S1 SHALL FAIL）、把 `new SceneProcessConfig(miniBattleObjNum)` 改回无参（S2 SHALL FAIL）、把 `skillConfigManager` 改回不传 codec（S3 SHALL FAIL）；恢复后 GREEN。

## 6. 验证与提交（每个勾选须记录证据：命令、exit code、用例数、被测树 commit hash）

- [x] 6.1 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"` 后跑 `mvn -pl scene-server -Dtest=SceneConstructorInjectionTest test`。
- [x] 6.2 `mvn -pl all-in-one -am test-compile`（全模块编译）、`python scripts/ci/check_all.py`（8 步）、`python scripts/ci/check_hotswap_shape.py --all`。
- [x] 6.3 `openspec validate --changes`、`openspec validate --specs`、`git diff --check`。
- [x] 6.4 改动文件编码 / 行尾终检：Java 保持 CRLF、md 保持 LF、UTF-8 无 BOM；`git diff --stat` SHALL NOT 出现整文件重写；删除临时脚本与备份目录。
- [x] 6.5 `git add` + 本地 `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；change 保持活动（五项全部收口前不归档）。
- [x] 6.6 归档说明预留：无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库。


## 验证证据（2026-11-24，Java 21）

被验证树基线 HEAD=47a55b26663cd469b852f7f3bddf940bc221f262；本批 commit hash 见最终提交。

- 定向：`mvn -pl scene-server -Dtest=SceneConstructorInjectionTest test` → exit 0，
  BUILD SUCCESS，Tests run: 3 / Failures: 0 / Errors: 0 / Skipped: 0（S1 / S2 / S3）。
  开工前独立重跑 3 GREEN；折行修复后复跑仍 3 GREEN。
- 真红：3 个破坏点分别命中对应 scenario——
  `AskSelectHeroHandler` 恢复字段 `@Inject`（含补 `import javax.inject.Inject`）→ `scenarioS1` FAIL
  （field-level @Inject must be eliminated / field @Inject must be removed）；
  `SceneRuntimeBootstrap` 改回 `new SceneProcessConfig()` → `scenarioS2` FAIL
  （miniBattleObjNum must be injected into SceneProcessConfig）；
  `SceneConfigManagerConfiguration.skillConfigManager` 改回 `new SkillConfigManager()` →
  `scenarioS3` FAIL（factory must pass codec into SkillConfigManager）。
  三次均 `Tests run: 1`、Failures 1、exit 1、BUILD FAILURE；恢复后完整测试类 → exit 0、3 GREEN。
- 全库编译：`mvn -pl all-in-one -am test-compile` → exit 0，9 模块 SUCCESS（折行后复跑仍 SUCCESS）。
- `python scripts/ci/check_all.py` → exit 0，8 步 ALL CHECKS PASSED：encoding 2870 /
  language 1549 / battle-no-lock 662（allowlist 22 used 22）/ hotswap-shape 1243 均 0 违规；
  第 5 步 structural diff files=52 compared=52 changes=51（P1 报告，停服更新范围）；
  第 6 步 spotless:check / 第 7 步 checkstyle:check / 第 8 步契约测试全通过。
- `python scripts/ci/check_hotswap_shape.py --all` → exit 0，
  mode=all scanned=1243 / allowlist=0 / violations=0 / stale=0。
- 首轮 checkstyle 报 72 条 warning（33 条 `RegexpMultilineCheck` 连续空行 +
  39 条 `LineLengthCheck` 行宽 >120，均为批量改造 45 个类时残留）；按 checkstyle 报告
  精准折行 39 个文件签名 + 压缩连续空行后，`mvn -pl scene-server spotless:apply` 与
  `checkstyle:check` 均 exit 0，改动文件 warning 归零；info 级 545 条为存量 Javadoc 风格，不阻断。
- `openspec validate --changes` → exit 0，16 passed / 0 failed（含本 change）；
  `openspec validate --specs` → exit 0，110 passed / 0 failed；`git diff --check` → exit 0。
- 全库复核：字段型 `@Inject` 清零、35 处构造器 `@Inject` 保持不变；
  `决策 10` / `无注入来源` / `登记后续 change 补构造注入` 措辞计数为 0；
  `import javax.inject.Inject` 仅剩 35 个 Dagger 构造器注入文件。
- 编码 / 行尾终检：57 个交付文件，53 个 Java 保持 CRLF、4 个 md 为 LF、UTF-8 无 BOM，
  BAD=NONE；`git diff --stat` = 52 files changed / 726 insertions / 297 deletions，无整文件重写。
- 临时脚本（`_scene_ctor.py` / `_scene_factories.py` / `_scene_bootstrap.py` / `_scene_doc.py` /
  `_scene_red.py` / `_scene_fix.py`）与备份目录（`_scene_ctor_backup*` / `_scene_red_backup`）
  已全部删除，工作区只剩交付物。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer、不回写服务器知识库。

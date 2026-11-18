## 1. 建 change 与格式校验

- [x] 1.1 建活动 change `remove-unused-early-java-classes`（proposal / design / tasks /
      `duplicate-class-name-governance` 的 MODIFIED delta spec）。
- [x] 1.2 `openspec validate --changes` 通过，记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0（含本 change）。

## 2. 删除死代码

- [x] 2.1 `git rm` 四个文件：
      `common/src/main/java/.../common/message/MessageHandler.java`、
      `common/src/main/java/.../common/model/Position.java`、
      `scene-server/src/test/java/.../common/model/PositionTest.java`。
- [x] 2.2 删 `VirtualThreadServerFramework.java:107-139` 的
      `registerHandler(common.message.MessageHandler)` 重载（含 Javadoc 与
      `@SuppressWarnings`）；保留 `ChannelHandlerContext` import（`:146/:252` 仍在用）。
- [x] 2.3 确认 `common/message/`、`common/model/`、scene-server 侧 `common/model/`
      三个目录删空，且全库无残留**代码**引用（文档历史说明除外）。

## 3. 契约与文档订正

- [x] 3.1 修订主 spec `duplicate-class-name-governance` 的
      「语义不等价的同名类不得互相替换」Scenario（归档时按 MODIFIED delta 同步）。
- [x] 3.2 订正 `CODEBUDDY.md`：`:100-101` 的 `-Dtest=PositionTest` 示例、
      `:226-228` 的「接口是 `common.message.MessageHandler`（8 处活跃）」、
      `:230-231` 的整包说明、`:232-233` 的两份 Position 条目。
- [x] 3.3 订正 `.codebuddy/rules/Java代码格式规范.md`：`:130` 跨模块同包例子、
      `:140` 接口行、`:146-147` 坐标行、`:149+` 已删除清单。
- [x] 3.4 同步 `README.md:277-278` 的失效示例（README 纯 CRLF，回写须保持行尾）。
- [x] 3.5 归档 change `2026-10-31-resolve-duplicate-class-names` 所有文件**不改写**，
      只在新 change 中交叉引用「以本轮实测为准」。

## 4. 验证

- [x] 4.1 `mvn -pl common,scene-server -am test-compile -DskipTests` 编译通过。
- [x] 4.2 全量 `mvn test` 通过，记录退出码与各模块用例数（场景服应比基线少 13 例）。
      证据：EXIT=0 / BUILD SUCCESS；common 93 / scene-server 1122 / gate 18 / login 14 /
      central 172 / balance 14 / robot 18，全模块 0 Failures / 0 Errors。
      scene-server 由基线 1135 降至 1122，**正好少 13 例**，即删掉的 `PositionTest` 用例数。
- [x] 4.3 `python scripts/ci/check_all.py` 端到端通过（编码 / spotless / checkstyle /
      `*ContractTest`）。
      证据：EXIT=0，四步全绿，`encoding: scanned=2291 violations=0`，JDK 21.0.12。
- [x] 4.4 全库 grep 残留引用复核；`git diff --check` 通过；修改既有文件保持行尾不变。
      证据：`--include=*.java --include=*.yml --include=*.xml` 全库零代码残留
      （仅 `.idea/workspace.xml` 的 IDE 本地状态，非代码引用）；`git diff --check` 通过；
      `VirtualThreadServerFramework.java` 与 `README.md` 保持纯 CRLF，其余保持纯 LF。
- [x] 4.5 **单独本地 commit（不 push）**，commit message 注明本 change 名与「第一批：删除死类」。

## 5. 文档沉淀（按 `移植文档沉淀规则.md`）

- [x] 5.1 派 `doc-syncer`（server token `common`，知识库目录
      `docs/cppToJava/servers/common/`），只增不覆盖地追加一节：
      C++ 侧无 `MessageHandler` 接口 / `Position` 结构、Java 早期自造的两个类已删除、
      权威清单与 spec 已订正、归档 change 的「必须保留」结论以本轮实测为准。
      `details/` 主文档未覆盖时只在 `00-索引.md` 登记，不预造空文档。
- [x] 5.2 主 agent 复核 doc-syncer 产出（行尾 / 纯追加 / 引用准确性），提交文档改动。
      证据：`git diff --numstat` = 31 增 / 0 删；行尾 CR=0 LF=76、UTF-8 无 BOM；
      C++ 绝对路径、1122 例、归档 change 旧结论的交叉引用逐条核对一致。

## 6. 归档

- [x] 6.1 勾选本文件全部条目并补齐证据；`openspec validate --changes` 通过。
- [x] 6.2 归档 change（移入 `openspec/changes/archive/2026-11-18-remove-unused-early-java-classes/`），
      按 MODIFIED delta 替换主 spec 的 Requirement，本地 commit（不 push）。

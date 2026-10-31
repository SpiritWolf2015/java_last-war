## Context

上一批 `scene-server`（归档为 `2026-10-30-normalize-java-code-format`）已验证这套清理模板可行：
约 6900 条违规 → 0，分 4 个 `format-only` commit，1012 个测试全绿。本批把同一模板应用到 `common`。

`common` 与 `scene-server` 的三点差异，决定了本批不能简单照抄：

1. **依赖方向相反**：`common` 是其余 7 个模块的编译依赖（协议、网络骨架、线程模型、Nacos 连接器、
   心跳）。`scene-server` 批次只需验证自身；本批若引入语义回归，会在**所有模块**上暴露，
   因此验收必须覆盖全模块编译与全模块测试。
2. **含敏感的网络与协议代码**：`NetUtils` 的小端帧格式、`ServerToServerMessageEncoder/Decoder`、
   `VirtualThreadNettyServer` 中被刻意注释掉的 `IdleStateHandler`（见 CODEBUDDY.md「已知陷阱」）。
   这些位置的大括号与空行改动必须零语义影响——本批只做排版，不碰任何一行逻辑。
3. **首次出现泛型参数命名争议**：`DataAccessService<ID>`、`CacheableRepositoryImpl<T, ID>` 这类
   Spring Data / JPA 风格写法，被 Checkstyle 默认格式 `^[A-Z]$` 判为违规（12 条，全部是 `ID`，
   分布在 5 个文件）。`scene-server` 批次没有这类写法，所以当时未暴露。

存量基线（140 个源文件，2026-10-30 实测 2387 条）：行尾空格 1619、import 顺序 432、大括号位置 85、
超 120 字符 83、末尾换行 70、`LOGGER` 命名 59、连续空行 15、未使用 import 12、单句未加括号 10、
泛型参数命名 12、通配符 import 9、重复 import 1。

## Goals / Non-Goals

**Goals:**

- `common` 全量收敛到规范基线：`mvn -pl common spotless:check` 通过、Checkstyle `warning` 为 0。
- 泛型类型参数 `ID` 收敛为单字母 `I`，同步 Javadoc 与 `@param` 引用。
- 全程零语义变更：**全模块编译 + 全模块测试**通过，`git diff` 不含逻辑改动。

**Non-Goals:**

- 不改 `common` 的对外 API、协议线格式、消息 ID、Nacos 注册时序。
- 不做类拆分、依赖注入改造、线程模型调整等结构性重构。
- 不在本批处理 `common` 以外的模块。
- **不为本批放宽任何既有规范**（泛型参数走改代码路线，Checkstyle 规则保持 `^[A-Z]$`）。

## Decisions

**决策 1：完全复用 `scene-server` 批次的三段式 commit 结构**

自动项（Spotless）→ 人工项（通配符 import + `LOGGER`）→ 半自动项（Eclipse formatter 重排）→ 收尾，
四段各自独立 commit 并标注 `format-only`。上批已证明该结构可定点回滚、可分级 review，
本批沿用不再重新论证。泛型参数改名作为独立前置 commit，便于单独 review 标识符变动。

**决策 2：泛型类型参数改代码收敛为单字母 `I`，不放宽 Checkstyle 规则**

备选方案 A（采纳）：把 12 处 `ID` 改为单字母 `I`——保留 "ID" 语义的首字母，
且与同一声明里既有的 `T` 不冲突；同步 Javadoc 与 `@param` 中对该参数的引用，
并在改名处补 `@param <I>` 说明「主键类型」，弥补 `I` 相对 `ID` 的直观性损失。

备选方案 B（不采纳）：把 `ClassTypeParameterName` / `MethodTypeParameterName` 放宽为
`^[A-Z][A-Za-z0-9]*$`，保留 `ID`。团队选择 A，理由：
规范第 2.4 节「类型参数用单个大写字母」应保持**单一、可预测**的口径；
一旦为 `ID` 开口子，后续 `KEY` / `VALUE` / `DTO` 都会要求同等待遇，规则将失去边界。
可读性的损失由中文 Javadoc 说明承担，这比放宽规则更可控。

**决策 3：验收口径升级为「全模块编译 + 全模块测试」**

因为 `common` 被全部模块依赖。`mvn -pl common test` 只覆盖 3 个测试类，远不足以证明安全；
必须额外跑全量 `mvn test`（至少全模块 `clean compile`）。本批验收步骤因此比 `scene-server` 多一层。

**决策 4：proto 生成代码不纳入清理**

`common` 的 protobuf 生成物位于 `target/generated-sources/protobuf/java`，
Spotless 的 `<includes>` 已限定 `src/main/java`、`src/test/java`，
Checkstyle 已用 `BeforeExecutionExclusionFileFilter` 排除 `generated-sources`。
本批不再额外处理，也不调整这两处配置。

## Risks / Trade-offs

- **[格式化重排产生大 diff]** → 单独 commit 并标注 `format-only`；review 只看编译与测试结果。
- **[中文注释被折行破坏]** → formatter 已关闭 `comment.format_*`；本批同样做中文字符数守恒校验
  （上批实测删除 2341 / 新增 2341，差为 0）。
- **[误伤网络/协议代码的语义]** → 本批只做排版；`common` 的编解码与 Nacos 时序由既有测试与
  全模块编译兜底；发现任何非排版类改动立即回退该 commit。
- **[`logger` 与非 Logger 变量同名]** → 上批在 `RobotBehaviorTreeCompositeSemanticTest`
  踩过（`log` 是 `List<String>`）；本批沿用「diff 删除行含 `log.` 但文件无
  `static final Logger` 声明即回滚」的判定，不直接全局替换。
- **[泛型改名引入冲突或漏改]** → `I` 若与既有标识符冲突会在编译期暴露；Javadoc 中的 `ID` 需人工核对
  是「泛型参数」还是「主键概念」——后者不应改（例如 "主键 ID" 这类描述保持原样）。
- **[`common` 改动阻塞其它模块开发]** → 批次进行中不启动下一批；各 commit 均为纯格式或等价改名，
  任何时刻 `git revert` 都不影响业务改动。

## Migration Plan

1. 记录基线（已做：2387 条，见 proposal 表格）。
2. 泛型参数改名：12 处 `ID` → `I`，同步 Javadoc（独立 commit，可先于清理）。
3. 自动项：临时注释 pom 的 `ratchetFrom` → `mvn -pl common spotless:apply` → 恢复 → 编译 → commit A。
4. 人工项：9 处通配符 import 展开 + 52 处 `LOGGER` 重命名 → 编译 → commit B。
5. 半自动项：`mvn -pl common spotless:apply@format-full` → 中文守恒校验 → 编译 → commit C。
6. 收尾：处理剩余行宽（可折行则折，长字面量按例外保留）、补大括号 → commit D。
7. 验收：`mvn -pl common spotless:check` 通过、`mvn -pl common checkstyle:check` warning 为 0、
   `mvn -pl common test` 通过、**全模块 `mvn clean install -DskipTests` 与 `mvn test` 通过**。
8. 回滚：任一纯格式 commit 可单独 `git revert`。

## Open Questions

- 全量 `mvn test` 在本机耗时较长，是否接受用「全模块 `clean compile` + `common` 全量测试 +
  下游模块定向测试」替代？需团队确认验收强度。

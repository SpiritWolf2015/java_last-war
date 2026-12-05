# Design（2026-12-05 · 全量对齐协议消息 ID 默认值）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 文件与字段 | C++ `ThirdFunc/ProtoFile/` 与 Java `common/src/main/proto/` 各 26 个 proto，文件名集合一致；逐文件字段数合计 1619 = 1619，无 TYPE_DIFF / KEY_DIFF |
| default 总量 | C++ 410 处，Java 2 处（`GSToGC.BattleMatcherCount.msgid` 上一轮补、`GCToSS.removeid = -1` 存量），差异 408 处**全部单向为「C++ 有、Java 无」**，无值不一致 |
| 字段与类型 | `msgid` 247 / `msgnum` 90 / `mgsid` 71；`MsgID` 277 / `MsgNum` 88 / `MsgId` 43；408 个值全是枚举常量 |
| 文件分布 top5 | `GSToGC` 154、`GCToCS` 55、`CSToSS` 43、`SSToCS` 35、`GCToSS` 31；26 个文件全覆盖 |
| 枚举首值 | 各方向自己的 `eMsgTo..._Begin`（`GSToGC`=0、`GCToSS`/`CSToSS`=16384、`GCToCS`=8191 等）；408 处中 401 处 default ≠ 首值，7 处相等（无害） |
| 生成类实测 | `common/target/generated-sources/.../CSToSS.java:41174` 的 `CreateBattle` 构造器 `msgid_ = 16384`，C++ 期望 `eMsgToSSFromCS_CreateBattle` |
| Java 使用面 | 408 条消息中 165 个在 Java 里出现；189 个构造点、177 个显式 set 且值与 C++ default 全部一致（VALUE_MISMATCH 为空）、12 个未显式 set |
| 帧体 getter | 生产代码全库仅 1 处 `getMsgid()`（`NotifySSGameSwitchHandler.java:46` 日志），`serializer/` 零命中；Java 按帧头 msgId 分派 |
| 无残留 | 无 `Begin_VALUE` 常量、无 `setMsgid(..._Begin)`、无 `postMsgToGc(0, ...)` |
| 客户端 | Unity 按帧头 `case` 分派；`CGLCtrl_GameLogic.cs` 发包用 `(int)pMsg.msgnum` 作帧头，C# 生成产物带正确 default |
| 12 个暴露点 | `SimpleLoginHandler.java:108` `GSToGC.AskRet`（期望 5，实际 0）；11 处 `scene-server/ai/robot/*Action.java` 的 `GCToSS.*`（期望 16389~16409，实际 16384），帧头都正确、帧体无人读 |
| 知识库 | `proto` token → `docs/cppToJava/servers/common/`；按 `移植文档沉淀规则.md` 收尾回写 |

## 决策

### D1 · 逐字补齐 408 处 default

从 C++ 原件按 `(message, field, tag)` 精确映射，把 `[default = ...]` 追加到 Java 对应
字段行的 `= N` 之后，保持 C++ 的 `= 1[default = X]` 写法与原有 CRLF 行尾；
SHALL NOT 靠正则全库替换，SHALL NOT 改动其它字段、注释或行序。补齐后
`mvn install -pl common` 重新生成，核对生成类 `msgid_` 初值。

### D2 · 12 个构造点补显式 set

即使补了 default，也让这 12 处显式写出消息 ID 枚举（沿用项目既有
「不依赖隐式默认」的稳健取向）：`GSToGC.AskRet` 用
`eMsgToGCFromGS_GCAskRet`，11 处 `GCToSS.*` 用各自的 `eMsgToGSToSSFromGC_*`。
帧头实参、其它字段与下发时机逐字不变。

### D3 · 源码锁

新增定向测试，读取仓库根下 26 个 Java proto 与 C++ 只读原件，按字段解析 default 并
全量比对；再锁定 12 个构造点均含显式 `setMsgid` / `setMsgnum`；
任一侧删除 default 或去掉显式 set 即 FAIL。C++ 原件按只读绝对路径引用。

### D4 · 按模块分批验证

| 批次 | 内容 | 验证 |
|---|---|---|
| 批 1 | 26 个 proto 补 default | `mvn install -pl common -DskipTests`、生成类抽查、`mvn -pl common test` |
| 批 2 | gate-server 1 处 + scene-server 11 处 | 两模块定向测试与 `compile` |
| 批 3 | 源码锁 | `mvn test`（8 模块）、`check_all.py` 12 步、`openspec validate` |

## Risks / Trade-offs

- **[生成链]** 改 proto 后须 `mvn install -pl common`，否则其它模块看不到新默认值；
  本轮代码显式设 msgid，不依赖生成类默认值。
- **[范围]** 上一轮主 spec 的「SHALL NOT 全量补齐」在本轮解除，用 MODIFIED delta 订正，
  保留原 requirement 标题与两个 scenario 名称。
- **[冻结线格式]** 只补 default 声明与 12 处帧体赋值，字段结构、帧头 msgId、其它字段语义不变。

## 实施复核（2026-12-05 · 收尾前）

- 批 1 按 `(message, field, tag)` 精确插入 408 处 default，分布在 26 个文件
  （`GSToGC` 154 / `GCToCS` 55 / `CSToSS` 43 / `SSToCS` 35 / `GCToSS` 31 等），
  `git diff` 为 408 增 408 删；全部文件保持纯 CRLF、无 BOM，字段顺序与注释不变。
  复比对：两侧 26 文件 / 1619 字段 / 410 default / 409 个消息 ID 字段且全部带 default，零差异。
  `mvn install -pl common` 后生成类 `CSToSS.CreateBattle` 的 `msgid_` 由 16384 变 16500。
- 批 2 的 12 处显式设置全部落地（1 处 `.setMsgid`、11 处 `.setMsgnum`），
  单行构造改写为构造链；`RobotMoveToLockedTargetAction` 构造链里的空行被替换，无语义变化。
- 批 3 源码锁内嵌 409 条基线，不依赖外部只读目录在 CI 上存在。首次实现因
  `enumContains` 用 `contains(value + " =")` 而漏判 `eMsgToSSFromCS_ReportSSMsg= 16432`
  这类无空格写法，改为正则后通过。实测两类真红：临时删一处 default、
  临时删一处显式 set，均 `Tests run: 2, Failures: 1`，恢复后复跑全绿。
- 分批与全量验证：批 1 `mvn -pl common test`、批 2 `mvn -pl gate-server -am test` 与
  `mvn -pl scene-server test`、批 3 `mvn test`（8 模块）、`check_all.py` 12 步
  `ALL CHECKS PASSED`、`openspec validate --changes --specs` 151 passed 0 failed。
- 知识库按 `proto` token 回写 `docs/cppToJava/servers/common/details/04-*.md`，
  在 `details/03` 与 `00-索引.md` 末尾追加闭环记录（只增不改）；主 agent 复核后
  订正 4 处中性路径措辞，避免归档后过时。

## 架构原则对照

- 冻结线格式：不改字段结构与两种线格式的分派方式。
- 路由唯一归属：不改任何消息 ID 归属与分派表。
- 完整移植：408 处声明与 C++ 原件逐字一致，不留「靠枚举首值兜底」的隐性契约。
- 只读外部源码：C++ `ThirdFunc/ProtoFile/` 仅作 Read / Grep，SHALL NOT 写入。

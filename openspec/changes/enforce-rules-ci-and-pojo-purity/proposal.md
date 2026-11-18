## Why

上一轮把项目规则硬化为 CI 门禁时，在 `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md`
「仍待后续 change」留了三项待办。本 change 一次落地：

1. **POJO 贫血化销项示范**：`UserNetInfo.isValid()` 这个带业务判定的方法仍留在 `InBattlePojo`
   里，且该类登记在 `BattleLayerContractTest.KNOWN_POJO_HANDWRITTEN_CLASSES` 的 36 项渐进缺口清单中。
   需要一个「逻辑方法迁 service + 访问器交 Lombok + 销项」的可复用示范，为后续 35 个类打样。
2. **「中文注释 / 英文 log」语言规则零执行点**：`.codebuddy/rules/Java注释与日志语言规则.md`
   长期只靠 review，`config/checkstyle.xml` 无任何语言类规则。需要双向扫描器并接入 CI。
3. **「战斗内无需额外加锁」未成文、无检查点**：该结论只在 C++ 考古文档
   `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md §10` 与
   `docs/cppToJava/battle/SceneServerAnalysis/01-C++消息与线程模型.md §6` 里，
   `.codebuddy/rules/` 与 `openspec/architecture-principles.md` 对「锁 / 线程安全」零表述。
   需要先写成可判定规则（违规 API 清单 + 包范围 + 白名单），再加 CI 脚本。

## What Changes

- **批次 1（POJO 销项示范）**：`UserNetInfo.isValid()` 迁入 `battle/service/UserNetInfoService`
  （静态纯判定、`implements InBattleService`，controller→service 单向）；`UserNetInfo` 用
  `@Getter`/`@ToString` 接管 2 个 getter 与 `toString`，源码零手写方法；3 处调用点改调 service；
  从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 销项并补语义锁定测试。
- **批次 2（语言规则 CI）**：新增 `scripts/ci/check_language.py`，双向检查
  「日志/System.out/异常消息含中文」与「英文说明性注释」，逐条映射规则第 4 节例外；
  修 6 处中文异常消息 + 4 处 `default no-op` 存量；接入 `check_all.py`。
- **批次 3（零锁规则 CI）**：新增 `.codebuddy/rules/战斗内线程安全与零额外加锁规则.md`
  （可判定：违规 API 清单 + 战斗逻辑层包范围 + §10.3 保留清单白名单 + C++ N+1 依据）；
  新增 `scripts/ci/check_battle_no_lock.py`（默认禁止 + 文件级白名单 + stale 销项）；
  接入 `check_all.py`。
- 三批共用一个活动 change，各自独立回归、单独本地 commit（不 push），全部完成后才同步主 spec 并归档。

## Capabilities

### New Capabilities

- `comment-and-log-language`：Java 源码注释 SHALL 用简体中文、运行时输出 SHALL 用英文，
  且 SHALL 由 CI 门禁按规则第 4 节例外白名单双向拦截。
- `battle-thread-safety`：战斗逻辑层运行态 SHALL NOT 使用并发保护 API；并发保护只允许留在
  §10.3 论证过的跨线程边界，且 SHALL 由 CI 门禁拦截新增违规。

### Modified Capabilities

- `battle-pojo-anemia`：新增「业务判定方法 SHALL 迁入 service 层、POJO 完成销项登记」约束，
  作为既有「POJO 零手写方法」requirement 的落点补充。

## Impact

- **代码**：`UserNetInfo.java`、3 处调用点、`BattleService`/`BattleMessageOutbound`（不改签名），
  新建 `UserNetInfoService`；6 处测试异常消息改英文、4 处 `default no-op` 注释改中文；
  新建 `BattleLayerContractTest` 语义锁定用例。
- **CI**：`check_all.py` 从 4 步扩到 6 步；新增 2 个 Python 脚本；`ci.yml` 注释与总索引待办同步。
- **规则**：新增 1 份成文规则；`CODEBUDDY.md`、`openspec/config.yaml` 视需要补引用。
- **C++ 语义**：本轮无新考古结论，仅把既有 `BATTLE_THREAD_OWNERSHIP_AUDIT.md §10` 结论硬化为
  Java 侧规则与门禁；按 `移植文档沉淀规则.md` 收尾仍派 doc-syncer 在 `ss` 知识库追加交叉引用
  （只增不改），登记「结论已硬化为 CI 门禁」。
- **不做**：不引入新 Lombok 依赖（项目已有）、不改 `GameUnit` 等其余 35 个类、不补 RTT 计算、
  不改动 §10.3 保留清单里的任何并发实现、不 push。

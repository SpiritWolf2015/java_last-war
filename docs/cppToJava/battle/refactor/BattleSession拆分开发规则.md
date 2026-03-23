## `BattleSession` 拆分开发规则（长期执行）

### 1. 目标与适用范围
- **目标**：保证后续 C++ 场景服务器移植过程中，`BattleSession.java` 维持“线程边界 + 系统装配 + 对外 facade”角色，不再回退为超级类。
- **适用范围**：`scene-server` 下所有涉及战斗逻辑的新增/改造代码，尤其是从 C++ `CSSBattle`、`CSSGameUnit`、`CSSEffectMgr`、`Guide` 相关逻辑迁移时。

---

### 2. `BattleSession` 职责白名单（只允许做这些）
`BattleSession` 仅允许承担以下职责：
- **线程边界**：battle 外线程写入收口（`enqueueWriteIfNeeded(...)` / `submitCommand(...)`）。
- **系统装配**：持有并装配 `Battle*Service` / `Battle*System`。
- **phase 编排 facade**：`processUnitTick/processPassiveTick/...` 这类薄转发。
- **对外 API facade**：保持签名稳定，对外转发到对应 service/system。
- **少量兼容桥接**：仅用于兼容历史测试反射/旧调用（必须有注释标明“兼容桥接”）。

---

### 3. `BattleSession` 禁止项（红线）
以下内容**禁止**直接写入 `BattleSession`：
- **业务状态容器新增**：禁止新增复杂运行态 Map/List/状态机字段（应下沉到 `world/service/system/model`）。
- **大段业务算法**：禁止直接实现出生、伤害、技能链、AOI、引导规则等核心算法。
- **跨模块流程编排细节**：禁止在 `BattleSession` 写长链路 switch/if 分支承载业务策略。
- **重复线程门禁模板**：禁止新增 `shouldEnqueueToBattleThread()+submitCommand(...)` 重复样板，必须走统一 helper。

---

### 4. 新逻辑落点规则（强制）
新增逻辑必须按职责落到以下目录：
- **运行态与数据模型**：`battle/model`、`battle/world`
- **battle 主循环阶段**：`battle/system/*TickSystem`
- **非 tick 的业务服务**：`battle/system/*Service` 或 `battle/world/*Service`
- **复杂适配层**（兼容/门禁/深度控制）：`battle/effect/*Facade`（或同类 facade）

若新增能力无法归类，先补一层独立 service/facade，再由 `BattleSession` 单行委托。

---

### 5. 线程边界规则（强制）
- 所有 battle 写操作必须由 `BattleSession` 线程门禁收口。
- 需要“返回 submit 成功/失败语义”的入口，使用 `enqueueWriteIfNeededWithResult(...)`。
- 只需要“是否异步转发”的入口，使用 `enqueueWriteIfNeeded(...)`。
- 禁止在新业务类中直接复制 battle 线程判定逻辑。

---

### 6. 兼容桥接规则（反射/历史调用）
- 对被测试或历史逻辑通过反射调用的方法（如 `process*`）可保留**私有桥接壳**。
- 桥接壳必须满足：
  - 仅做参数兜底 + 单行委托；
  - 注释写明“兼容历史反射入口”；
  - 不承载新业务逻辑。

---

### 7. 变更门禁（MR/PR 必查）
每次涉及 `BattleSession` 的提交，必须同时满足：
- **门禁 1**：`BattleSession` 新增代码以 facade/bridge 为主，不新增大段业务实现。
- **门禁 2**：新增业务逻辑必须存在对应 service/system/model 文件变更。
- **门禁 3**：不得新增重复线程门禁模板。
- **门禁 4**：相关定向测试通过（至少覆盖本次触达模块）。

建议把以下命令作为最小回归集：
- `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`
- 若触达 spawn/guide：
  - `mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,AltarBornSoldierSpawnTest" test`
- 若触达 effect chain：
  - `mvn -pl scene-server "-Dtest=BattleEffectChainServiceTest,RangeEffectTest,PassiveSkillSystemTest" test`

---

### 8. C++ 移植落地流程（标准 SOP）
1. **先定职责**：确认该 C++ 逻辑属于 state / tick phase / service / facade 哪一层。
2. **先建承载类**：在目标目录创建或扩展对应 service/system/model。
3. **再接 facade**：`BattleSession` 只加参数校验、线程门禁和单行委托。
4. **补兼容桥接**：若存在反射或旧入口依赖，增加最薄桥接壳。
5. **跑定向回归**：按触达模块执行最小测试集。
6. **最后审查**：按“变更门禁”四条逐项打勾。

---

### 9. 例外处理
若必须在 `BattleSession` 暂存逻辑（紧急修复/止血）：
- 需在注释中标记 `TODO(refactor):` 和迁出目标类；
- 同一需求内必须给出后续迁出计划；
- 后续迭代优先清理，不得长期保留。

---

### 10. 与现有文档关系
本规则与以下文档配套执行：
- `docs/cppToJava/battle/refactor/BattleSession拆分实施方案.md`

当实施方案有新阶段时，本规则优先保证职责边界不回退；若两者冲突，以“`BattleSession` 不承载业务实现”原则为最高优先级。

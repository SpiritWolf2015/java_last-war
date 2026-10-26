# openspec 待办 change 优先级

> 由用户 2026-10-26 拍板。来源：`change-review`（WF-3）对 `battle-hero-variety` 的评审 finding
> + 评审前已发现的问题。实施顺序即下表顺序，完成后逐个归档。

## 待办序列

| # | change | 级别 | 当前产物 | 状态 |
|---|---|---|---|---|
| 1 | `add-bootstrap-hero-variety-tests` | high | proposal | 待实施 |
| 2 | `fix-ai-seat-heroid-reconnect` | medium | proposal / design / tasks / specs | 待实施（已过 `openspec validate`） |
| 3 | `springify-hero-birth-config-manager` | low | proposal / design / tasks / specs | 已实施并归档（2026-10-26） |
| 4 | `align-default-hero-id-with-cpp` | medium | proposal | 待实施 |

## 排序理由

1. **测试优先**：第 1 位是补 `BattleService` 接入链路的测试。后续三项改动都落在同一条链路上，
   没有测试守护就等于在盲区里改（当前状态：分配器单测全绿，但接入行为无人断言，
   会给出"已覆盖"的错觉）。
2. **次之修真实行为缺陷**：第 2 位是 AI 座位重连 `heroid` 恒为 0，属于可观测的功能不一致。
3. **再清理规则违规**：第 3 位是 `new HeroBirthConfigManager()` 违反《禁止手写进程级单例》。
   单点改动、无其它使用点，风险低，但价值也相对低，故排在修缺陷之后。
4. **最后做语义对齐**：第 4 位把硬编码 10001 改成按 mapId 取（C++ `mapid=1000 -> 19999`）。
   它有两个前置：**依赖第 1 位的测试兜底**，且需要先定口径——
   `19999` 不在机器人池区间 10000~15000 内，"默认英雄是否必须在池内"未定则无法实施。

## 依赖关系

```
#4  ──依赖──▶  #1（先有测试兜底）
#4  ──依赖──▶  口径确认（默认英雄是否必须在机器人池内）
#2、#3 相互独立，可并行
```

## 不在此序列的 change

- `port-cpp-battle-finish-rules`：移植主线（战斗结束规则），不是评审发现的修复，
  规模大且阶段一是阻塞式盘点，另行安排。
- `battle-hero-variety`：已实施完成（代码已提交），仅剩 4.4 Unity 联调待人工执行。

## 实施建议（是否上 workflow）

- **#1 补测试**：单文件改动，用单个 `test-backfiller` 角色即可，**不必上 WF-2**。
- **#2 回写 characterTypeId**：改 `BattleService` 一处 + 测试，也建议单 agent。
- 只有在一次要改多个不相交文件集时，才值得启动 `porting-implement`（WF-2）。
  判断标准见 `multi-agent-collaboration.md` §1：能否画出交集为空的文件所有权表。
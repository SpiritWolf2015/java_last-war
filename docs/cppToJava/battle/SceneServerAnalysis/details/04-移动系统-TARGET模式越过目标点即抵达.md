# 04-移动系统-TARGET模式"越过目标点即抵达"语义

> 沉淀时间：2026-10-28（联调后修复，commit `14d28611`）
> 关联文档：`04-移动系统-AStar寻路与位移执行链.md`、`04-移动系统-起步100ms预检、贴边转向与Tar重寻路节流.md`、
> `06-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md`（兵线推进游标阈值）

---

## 背景与范围

2026-10-28 联调现象：**兵线小兵原地踏步、永远推进不到下一个路点**。根因不在 AI，而在位移执行的最后一步——
Java `GameUnit#updateMove` 直接推进整步，当"本 tick 步长 > 到目标点的剩余距离"时会越过目标点，
下一 tick 方向翻转再整步退回去，单位在两个点之间无限过冲震荡，永远触发不了"距离阈值内视为到达"的判定。

C++ 的对应收口是 `CSSMoveMgr::CheckTargetMoveStatus`（`SSMoveMgr.cpp:502-534`）：
**TARGET 模式下，只要越过目标点就算抵达**，判定方式是"到目标点的方向向量发生符号翻转"。

本文只覆盖"最后一步怎么收口"，不展开：

- A* 求路、路径压缩、动态阻挡离散化（见 `04-移动系统-AStar寻路与位移执行链.md`）
- 起步 100ms 预检、DIR 的 `TryTurnDir`、150ms 失败节流（见 `04-移动系统-起步100ms预检、贴边转向与Tar重寻路节流.md`）
- ForceMove / `ResetPos` 收尾（见 `04-移动系统-ForceMove边界与ResetPos.md`）

---

## 结论摘要

1. **C++ 的"抵达"不是距离阈值，而是方向符号翻转**：`SSMoveMgr.cpp:524-526` 用
   `oldDir = target - beforeMovePos` 与 `nowDir = target - curPos` 逐分量比较，
   只要 `x` 或 `y` 任一分量符号翻转（含取 0）即判定"已越过目标点"。
2. **判定发生在 `TryMove` 成功之后**：`SSMoveMgr.cpp:418-424`，位于 `OnHeartBeat` 的
   `do { ... } while(moveTargetNum > 0)` 循环内，每 tick 每个成功移动的对象都会过一遍。
3. **越过之后只有两种出口**：`AddMoveStep()` → `SetNextMovePoint()` 成功则 `OnStartMove(dir)` 继续走向下一路点；
   失败则 `SetMoveStatus(SSMoveObjectStatus_Stand)` + `OnMoveBlock()` 收口停止（`SSMoveMgr.cpp:527-533`）。
4. **只有 TARGET 模式走这条判定**：开头两道 early-return 把 `GetMoveType() != SSMoveObjectMoveType_Tar`
   与 `GetMoveStatus() == SSMoveObjectStatus_ForceMove` 排除在外（`:503-509`）。
5. **Java 的等价修法不是"复刻符号翻转"，而是把最后一步截断到目标点上**
   （`GameUnit.java:2484-2494`，`moveDistance = min(moveDistance, targetRemainDistance)`）：
   截断后单位精确落在目标点上，下一 tick 自然满足距离到达判定。两种写法结果等价，截断更好测。
6. **震荡的放大条件很苛刻也很常见**：只要 `speed * deltaTime > 剩余距离` 就会发生；
   小兵 `n32MoveSpeed=590`、tick 间隔偏大或被阻挡后重寻路时尤其容易命中。

---

## 关键类与职责

| 类 / 函数 | 职责 | 位置 |
| --- | --- | --- |
| `CSSMoveMgr::CheckTargetMoveStatus` | TARGET 模式"是否越过当前目标点"的唯一判定点 | `SSMoveMgr.cpp:502-534` |
| `ISSMoveObject::GetBeforeMovePos` | 本 tick 移动**前**的坐标，用于构造 `oldDir` | `SSMoveObject` |
| `ISSMoveObject::AddMoveStep / SetNextMovePoint` | 推进路径游标；返回 FALSE 表示已到末点 | `SSMoveMgr.cpp:528-530` |
| `CSSMoveMgr::TryMove` | 真正的位移与碰撞回退，返回是否移动成功 | `SSMoveMgr.cpp:421` 调用 |
| Java `GameUnit#updateMove` | tick 内推进位移；新增最后一步截断 | `scene-server/.../gameobject/unit/GameUnit.java:2484` 附近 |

---

## 核心函数与调用链

```
CSSMoveMgr::OnHeartBeat                       SSMoveMgr.cpp（心跳主循环）
  ├─ CalculateStepMoveTarget(now)             :407
  └─ do {
       TryMove(pMObject, now, moveDist)       :421   成功 → moveDist 为本 tick 实际位移
         └─ CheckTargetMoveStatus(pMObject, moveDist)  :424
              ├─ early-return：非 Tar 模式 / ForceMove 中           :503-509
              ├─ GetNowMoveIntTar(targetIntPoint) 失败 → return      :513-516
              ├─ targetPoint = GetRegionCenter(...)
              ├─ oldDir = targetPoint - GetBeforeMovePos()
              ├─ nowDir  = targetPoint - GetColVector()
              └─ if 符号翻转（x 或 y 任一）                          :524-526
                   ├─ AddMoveStep()
                   ├─ SetNextMovePoint() == FALSE → Stand + OnMoveBlock()（抵达终点）  :529-533
                   └─ TRUE → OnStartMove(GetDir())（继续走向下一路点）                 :535
     } while(moveTargetNum > 0);
  └─ 剩下不能移动的 → Stop(now)                :438-441
```

---

## 算法语义 / 技术细节

### 1. 判定式逐字拆解

```cpp
if((oldDir.x>=0 && nowDir.x<=0)||(oldDir.x<=0 && nowDir.x>=0)||
   (oldDir.y>=0 && nowDir.y<=0)||(oldDir.y<=0 && nowDir.y>=0)){
    pMObject->AddMoveStep();
    ...
}
```

- `oldDir` 是**移动前**位置指向目标点的向量，`nowDir` 是**移动后**位置指向目标点的向量。
- 两者任一分量异号（或任一端为 0）⇒ 该分量上已经跨过目标点 ⇒ 判"已抵达"。
- 注意是**逐轴 OR**，不是向量点积、也不是距离比较：斜向移动时只要一个轴越过就算，
  这在"目标点恰好在单位侧面"时也会提前判抵达，是 C++ 的既有行为（工程上可接受：下一步立刻重定方向）。
- 注释里还留着被弃用的旧写法 `if((distToPoint - movedLength) < (movedLength/2))`（`:520-522`），
  **不要照抄**——那正是会震荡的版本。

### 2. 与 `GetBeforeMovePos()` 的耦合

`oldDir` 取的是"本 tick 起手时"的位置，而不是"上一 tick"的位置。
所以哪怕单位被碰撞回退、本 tick 净位移为 0，只要 `beforeMovePos` 已在目标点另一侧也会被判抵达。
Java 侧用"截断到目标点"绕开了这个耦合。

### 3. ForceMove 为什么被排除

`SSMoveObjectStatus_ForceMove` 是技能强制位移（击飞/冲锋），它的收口在 `ResetPos(...)`
与效果生命周期里，路径游标不属于它。混进来会提前 `AddMoveStep` 打乱原路径。

---

## 为什么这样设计

- **用"越过"而不是"到达半径"**：目标点是格子中心（`GetRegionCenter`），单位速度差异很大
  （英雄/小兵 590、被加速/减速后不同）。固定半径要么过松（高速单位一步跨过、判定滞后一帧），
  要么过紧（低速单位永远进不去）。符号翻转对速度完全不敏感。
- **放在 `TryMove` 之后而不是之前**：先真移动、再看是否跨过，能保证"碰撞回退"等修正已经生效，
  判定用的是最终坐标。
- **与 `SetNextMovePoint` 联动**：抵达判定与"切换下一个路点"是同一处代码，
  避免了"判定抵达"和"推进游标"两处状态不一致的经典 bug。

---

## 优点 / 局限 / 坑点

### 优点

- 与速度、帧率无关，天然免疫大步长。
- 抵达与切点同一处完成，状态一致。

### 局限与坑点

1. **逐轴 OR 会"提前"判抵达**：斜向接近时单轴翻转即算到点，单位可能停在目标点的斜侧而非正中。
   C++ 接受这个误差；Java 若改成"两轴同时翻转"会与 C++ 行为不同（不建议）。
2. **依赖 `GetBeforeMovePos()` 的正确维护**：如果 Java 侧没有等价的"本 tick 起手位置"，
   直接照抄符号翻转会失效。这也是本次改用截断方案的原因之一。
3. **`else` 分支里有一段空调试代码**（`oldDir.Length() < nowDir.Length() → int abc = 0;`，`:537-539`），
   是残留，**不要照抄**。

---

## Java 迁移提示

| C++ 语义 | Java 落点 | 状态 |
| --- | --- | --- |
| TARGET 模式越过目标点即抵达 | `GameUnit#updateMove`：先记录 `targetRemainDistance`（本 tick 到当前目标点/终点的剩余距离），再 `moveDistance = min(moveDistance, targetRemainDistance)`（`GameUnit.java:2484` 附近） | ✅ 已对齐（等价写法：截断） |
| 抵达后推进下一路点 / 停止 | 保留 Java 原有的"距离阈值内视为到达 + 推进 waypoint"逻辑；截断后该阈值必然被满足 | ✅ 已对齐 |
| 回归测试 | `battle/system/SolderBornHpAndMoveTest`（兵线推进不再震荡） | ✅ 已加 |

**为什么 Java 用截断而不是照抄符号翻转：**

- Java 侧没有 `GetBeforeMovePos()` 这一"本 tick 起手位置"的严格对应物，强行复刻会引入新的状态字段。
- 截断后单位精确落在目标点上，距离到达判定是纯函数式的，更好断言（测试里直接断言坐标）。
- 结果等价：C++ 越过即抵达 ⇒ 下一步从目标点继续；Java 落在目标点 ⇒ 下一步从目标点继续。

**仍需注意**：截断只处理"到当前目标点"的最后一步，不影响 `TryTurnDir` / 动态阻挡回退 / ForceMove，
这些路径上的大步长仍然由各自的保护阈值兜底。

---

## 源码定位

### C++（只读）

| 文件 | 位置 |
| --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSMoveMgr.cpp` | 407 `CalculateStepMoveTarget`、418-424 `TryMove` + `CheckTargetMoveStatus` 调用、502-534 `CheckTargetMoveStatus` 定义与判定式、520-522 被弃用的旧判定注释、537-539 残留调试代码 |

### Java

| 文件 | 位置 |
| --- | --- |
| `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnit.java` | `updateMove`（`targetRemainDistance` 记录 + 最后一步截断，:2484 附近） |
| `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/SolderBornHpAndMoveTest.java` | 兵线推进回归 |

---

## 【待确认】—— 不要当作结论使用

1. C++ 判定式是**逐轴 OR**，本文按源码直读得出；未在联调中构造"斜向接近"用例验证客户端表现差异，
   故"提前抵达"是否会造成视觉抖动**未实证**。
2. Java 截断方案与 C++ 符号翻转在"本 tick 位移被碰撞回退"这一分支上是否严格等价，**未做逐帧比对**。
3. `GetBeforeMovePos()` 在 C++ 中的写入时机（是否仅在 `CalculateStepMoveTarget` 内更新）未跨文件追查，
   本文对它的描述基于 `CheckTargetMoveStatus` 内用法推断。

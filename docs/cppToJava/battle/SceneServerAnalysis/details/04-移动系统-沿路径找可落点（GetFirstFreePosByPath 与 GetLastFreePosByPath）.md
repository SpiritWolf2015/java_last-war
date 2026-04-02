## 背景与范围

这篇文档专门解释 **C++ SceneServer 中“位移目标点本身不可落时，为什么不是随便在周围找空位，而是要沿原路径找可落点”** 这条语义链。

它重点覆盖：

- `CSSBattle::GetFirstFreePosByPath(...)` / `GetLastFreePosByPath(...)` 的 battle 级语义
- `CSSSkillEffect_Move::ResetPos(...)` 如何在瞬时 MOVE 分支里选择“前探”或“回退”策略
- Java `BattleSpaceService` / `BattleSession` / `SkillEffectFactory` 对这层语义的当前承载点

本文不展开：

- 普通 `MoveDir/MoveTar` 的完整寻路主链（详见 `04-移动系统-AStar寻路与位移执行链.md`）
- ForceMove 结束态 `ResetPos(..., TRUE)` 与 `ifImpact=false` 的长尾差异（详见 `04-移动系统-ForceMove边界与ResetPos.md`）

---

## 结论摘要

- **C++ 的“安全落点”至少有两种不同语义：** `ResetPos/GetAroundFreePos` 是“围绕目标点找空位”，`GetFirstFreePosByPath/GetLastFreePosByPath` 是“沿原路径找空位”。
- **`GetFirstFreePosByPath(...)` 的意图是“从目标点往回退，拿到最靠近目标的首个可落点”。** 这主要服务于瞬时 MOVE：目标点本身撞墙/进黑区时，尽量沿原方向退回，而不是横向跳格。
- **`GetLastFreePosByPath(...)` 的意图是“从当前位置往目标点推进，停在撞上阻挡前的最后合法点”。** 这更接近普通移动/强制位移的“沿轨迹回退”。
- **`CSSSkillEffect_Move::ResetPos(...)` 在 `bIfCheckCollide=true` 时不会直接 `ResetPos(targetPos)`，而是先走 battle 级路径语义，再统一 `GetBattle()->ResetPos(..., TRUE)` 做最终安放。**
- **Java 现在已经显式补齐了 battle 级 `getFirstFreePosByPath(...) / getLastFreePosByPath(...)` 接口。** 其中 MOVE 的 `speed<=0` 分支已改成优先 `getFirstFreePosByPath(target, current)`，不再只在目标点周围找空位。
- **当前仍有一个需要保留为“继续验收”的疑点：** C++ `GetLastFreePosByPath(...)` 的源码字面判定使用了 `pGU->GetColSphere()` 的当前中心，而不是循环中的 `cTempPos`；它与函数名/设计意图并不完全一致，Java 当前对齐的是“设计意图”，不是照抄这段可疑字面行为。

---

## 关键类与职责

### 1. C++ `CSSBattle`

- 提供 `GetFirstFreePosByPath(...)` / `GetLastFreePosByPath(...)` / `ResetPos(...)` 这组三件套 battle 门面。
- 把“沿路径找点”和“最终同步状态/真正落座”区分成两层：先算候选点，再统一走 `CSSMoveMgr::ResetPos(...)`。

### 2. C++ `CSSSkillEffect_Move`

- 在 `Begin()` 的瞬时位移分支里决定是直接 Teleport、还是先沿路径找安全点再 Teleport。
- 在 `ResetPos(...)` 里通过 `bIFFindForward` 选择 `GetLastFreePosByPath(...)` 或 `GetFirstFreePosByPath(...)`。

### 3. C++ `CSSMoveMgr`

- 负责更底层的 `IfPosImpact(...)`、`GetAroundFreePos(...)`、`ResetPos(...)`。
- 它回答的是“这个点能不能站、如果不能往附近哪里挪”，而不是“应该沿哪条轨迹退回来”。

### 4. Java `BattleSpaceService` / `BattleSession`

- 现在已经承载 battle 级 `getFirstFreePosByPath(...)` / `getLastFreePosByPath(...)` facade。
- `BattleSpaceService.resetPos(...)` 继续负责“围绕目标点找空位”，而新增的 path API 负责“沿路径找空位”。

### 5. Java `SkillEffectFactory`

- MOVE 的 `speed<=0` 分支现已改成：优先按 battle 级路径语义取落点，再调用 `teleportTo(...)`。
- 这让 Java 的瞬时 Absolute/Opposite MOVE 更接近 C++ `CSSSkillEffect_Move::ResetPos(..., FALSE, TRUE, FALSE)` 的意图。

---

## 核心函数与调用链

### 1. C++ 瞬时 MOVE 的“沿路径回退”主链

`CSSSkillEffect_Move::Begin()`
→ `ResetPos(m_pMoveTarget, targetPos, dir, FALSE, TRUE, FALSE)`
→ `CSSSkillEffect_Move::ResetPos(...)`
→ `GetBattle()->GetFirstFreePosByPath(pTarget, pos, pTarget->GetCurPos(), pTargetPos)`
→ `GetBattle()->ResetPos(pTarget, pTargetPos, TRUE)`
→ `NotifyTeleportToGC(...)`

说明：

- 这里的 `FALSE, TRUE, FALSE` 很关键：
  - 不是结束态 `bIfEnd`
  - 需要做碰撞检查 `bIfCheckCollide`
  - 不是“从当前往前找”，而是“从目标往回找”
- 它表达的不是“目标点非法就随便挪开”，而是：
  - **尽量保持原位移方向与距离感，只在原轨迹上后退到第一个合法点。**

### 2. C++ battle 级“前探/回退”分叉

`CSSSkillEffect_Move::ResetPos(...)`
→ `if (bIFFindForward)`
→ `GetLastFreePosByPath(current, target)`

或：

`CSSSkillEffect_Move::ResetPos(...)`
→ `if (!bIFFindForward)`
→ `GetFirstFreePosByPath(target, current)`

说明：

- `GetLastFreePosByPath(...)` 更像“我正往前走，撞上之前最后能停哪”。
- `GetFirstFreePosByPath(...)` 更像“终点不合法时，从终点往回退，最先能站哪”。
- 两者都不是 `GetAroundFreePos(...)` 的别名；它们回答的问题根本不同。

### 3. Java 当前瞬时 MOVE 的对齐主链（已补齐 2026-04-02）

`SkillEffectFactory.resolveInstantMoveLanding(...)`
→ `BattleSession.getFirstFreePosByPath(targetPos, currentPos, objGuid, true, true)`
→ 若找到沿路径安全点则直接采用
→ 否则 fallback 到 `BattleSession.resetPos(targetPos, ...)`
→ `GameUnit.teleportTo(finalPos)`

说明：

- Java 现在已经把“沿路径找首个可落点”从 `resetPos(...)` 中显式拆出来。
- 这样做以后，`speed<=0` 的 Absolute/Opposite MOVE 不会再因为目标点阻挡而横向跳到一个“最近但不在原轨迹上”的空位。

---

## 算法语义 / 技术细节

### 1. `GetFirstFreePosByPath(...)` 的本质不是“找最近空位”，而是“找最贴近目标的路径内空位”

C++ `GetFirstFreePosByPath(...)` 的源码主干是：

- 从 `cStartPos` 开始按 100 单位步长往 `cEndPos` 走
- 每走一步就用 `IfPosImpact(...)` 检查该点能否停留
- 一旦遇到第一个不碰撞点，立即返回

在瞬时 MOVE 的典型调用里：

- `cStartPos = 目标点`
- `cEndPos = 当前点`

所以它语义上就是：

- **从目标点往回退，找到最靠近目标的首个合法点。**

### 2. `GetLastFreePosByPath(...)` 的设计意图更接近“沿轨迹回退”

按函数名和调用方式看，它本应表达：

- 从当前点往目标推进
- 每一步只要还能站，就更新 `rcOutPos`
- 一旦后续撞墙，`rcOutPos` 保留为最后一个合法点

Java 当前 `resetPosByPath(...)` 与新增 `getLastFreePosByPath(...)` 也是按这个意图实现的：

- 先做轨迹采样
- 首次撞到静态/动态阻挡时，用二分逼近边界
- 返回“阻挡前最后一个自由点”

### 3. C++ `GetLastFreePosByPath(...)` 当前存在“字面代码 vs 语义意图”疑点

源码里这一段尤其需要保留警惕：

- 循环变量明明在推进 `cTempPos`
- 但碰撞判定却写成了：
  - `ColSphere sph = pGU->GetColSphere();`
  - `IfPosImpact(pGU, sph.c.x, sph.c.y, sph.r, ...)`

这意味着按字面看：

- 它并没有直接拿 `cTempPos` 做判定
- 更像是在不断用“当前对象已有位置”去判碰撞

因此当前更稳妥的结论应是：

- **函数名、调用方语义、文档意图都指向“沿路径找最后可落点”**
- **但具体这段 C++ 字面实现仍值得继续验收，不宜机械照抄**

### 4. `ResetPos(..., TRUE)` 仍然不能省

无论先前是 `GetFirstFreePosByPath(...)` 还是 `GetLastFreePosByPath(...)`：

- C++ 仍会在得到候选点后继续 `GetBattle()->ResetPos(..., TRUE)`
- Java 现在也是先按 path API 取点，再让 `teleportTo(...)` 走统一 `resetPos(...)` 收口

这说明 battle/skill 设计上明确分成两层：

1. **路径层**：决定“应该沿哪条轨迹退/停”
2. **安放层**：决定“这个候选点最终能不能安全站住”

### 5. Java 新增 `getFirstFreePosByPath(...)` 的实现策略

当前 Java 版本采用的是：

- 从 blocked start 沿路径采样到 free end
- 一旦发现第一个 free sample，立刻在 blocked/free 之间做二分逼近
- 返回贴近阻挡边界的首个自由点

对应回归：

- `GameUnitMovementStabilityTest#testGetFirstFreePosByPathBacktracksAlongPathInsteadOfJumpingSideways`
- `GameUnitMovementStabilityTest#testGetLastFreePosByPathReturnsBoundaryPointBeforeBlockedCell`

这两条测试锁住了一个核心约束：

- **沿路径退/停时，结果应该贴着阻挡边界，而不是横向跳到别的格中心。**

---

## 为什么这样设计

### 1. 设计目标一：保住“位移方向感”

如果目标点非法时直接 `GetAroundFreePos(...)`：

- 落点可能会横向偏移
- 客户端看到的表现会变成“本来往前冲，结果斜着挪到旁边”

而沿路径找点可以尽量保证：

- 冲锋还是沿冲锋方向停下
- 击退还是沿击退方向回退
- 只是“在撞上阻挡前停住/退回一点”

### 2. 设计目标二：把“路径语义”与“最终安放”解耦

`GetFirst/LastFreePosByPath(...)` 关心的是：

- 这次位移**应该沿哪条轨迹收敛**

`ResetPos/GetAroundFreePos(...)` 关心的是：

- 这个点**最终能不能安全落地**

分开以后，skill/battle/move manager 的职责就比较清楚：

- effect 决定需要哪种路径语义
- battle 决定调用哪种门面
- move/space service 负责底层碰撞和安放

---

## 优点 / 局限 / 坑点

### 优点

- **表现更稳定**：不会因为目标点不可落就随机横向跳格。
- **职责更清晰**：path API 和 `resetPos(...)` 不再混成一个“万能落点修正”。
- **更利于迁移验收**：可以单独测试“沿路径退点”而不是只测最终是否不穿模。

### 局限

- **C++ `GetLastFreePosByPath(...)` 的源码字面行为仍不够自洽**：不能盲目当成完全可信的标准实现。
- **路径采样是工程近似**：Java 当前用采样 + 二分逼近，不是逐碰撞体解析求精确解。
- **动态阻挡口径仍有长尾**：尤其是远距阈值、半径叠加和站立对象筛选，需要继续跟 C++ 验收。

### 迁移时最容易踩的坑

- 把 `GetFirstFreePosByPath(...)` 误写成 `resetPos(targetPos)`，导致终点非法时横向跳格。
- 只补 path API，不保留最终 `resetPos(...)` 收口，导致仍可能落进 tri-block/动态重叠边界。
- 把 C++ `GetLastFreePosByPath(...)` 的当前可疑字面代码直接照抄，反而放大历史实现疑点。

---

## Java 迁移提示

1. **需要保住的核心语义**
   - 瞬时 MOVE 的非法终点要优先“沿原路径回退到首个可落点”，而不是“在周围找最近空位”。
2. **允许工程化调整的点**
   - Java 可以继续用采样 + 二分逼近实现 `getFirstFreePosByPath(...) / getLastFreePosByPath(...)`，不必机械平移 C++ 的 while 结构。
3. **下一轮优先验收的点**
   - `GetLastFreePosByPath(...)` 的 C++ 字面疑点
   - 动态阻挡远距阈值 / 半径叠加口径
   - ForceMove 结束态与 `ifImpact=false` 的统一收口强度

---

## 源码定位

### C++ 主干

- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `GetFirstFreePosByPath(...)`
  - `GetLastFreePosByPath(...)`
  - `ResetPos(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Move.cpp`
  - `Begin()`
  - `ResetPos(...)`
- `SceneServer/SSBattleMgr/SSMoveMgr.cpp`
  - `IfPosImpact(...)`
  - `GetAroundFreePos(...)`
  - `ResetPos(...)`

### Java 对应面

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/space/BattleSpaceService.java`
  - `getFirstFreePosByPath(...)`
  - `getLastFreePosByPath(...)`
  - `resetPos(...)`
  - `resetPosByPath(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`
  - 对应 facade 暴露
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/skill/SkillEffectFactory.java`
  - `resolveInstantMoveLanding(...)`
- `java_last-war/scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnitMovementStabilityTest.java`
  - `testGetFirstFreePosByPathBacktracksAlongPathInsteadOfJumpingSideways`
  - `testGetLastFreePosByPathReturnsBoundaryPointBeforeBlockedCell`
- `java_last-war/scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/skill/MoveEffectInstantPathLandingTest.java`
  - `absoluteInstantMoveShouldBacktrackAlongPathWhenTargetBlocked`


---

## 一句话记忆法

> **`resetPos(...)` 解决的是“附近哪能站”，`GetFirst/LastFreePosByPath(...)` 解决的是“沿原路径应该退到哪”；两者都对，回答的问题却完全不同。**

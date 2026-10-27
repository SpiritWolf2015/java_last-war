## 1. 视野半径对齐 C++（3000 世界单位）

- [x] 1.1 `GameUnitSightAdapter`：`MAX_SIGHT_RANGE` 200→3000、`DEFAULT_SIGHT_RANGE` 35→3000，`getLightDistance` 去掉 `Math.min` 钳制
- [x] 1.2 `SightSystem`：`DEFAULT_SIGHT_RANGE` 35→3000，`getSightRange` 去掉 `Math.min(r, 200)`
- [x] 1.3 `GameObject#visibilityRange` 默认 1000→3000（对齐 C++ 恒 3000）

## 2. owner 旁路（同阵营永久可见）

- [x] 2.1 `GameUnitSightAdapter#isInSightContainer` 实现：阵营 sight 且单位阵营相同 → true（对齐 `SSightMgr.cpp:79-81/:238-241`）

## 3. 测试与回归

- [x] 3.1 定向测试：3000 内可见、3000 外不可见；同阵营建筑不受距离限制
- [x] 3.2 `mvn -pl scene-server test` 通过
- [ ] 3.3 Unity 实测：能看到本方/敌方基地与炮台，走近野怪后出现

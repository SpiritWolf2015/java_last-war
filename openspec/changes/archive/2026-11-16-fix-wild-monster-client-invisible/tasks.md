## 1. 可观测性日志

- [x] 1.1 改 `scene-server/.../sight/notify/SightNotifyService.java`：新增 `LOGGER` 字段与 import
- [x] 1.2 在 `sendUnitsAppear`（单观察者路径）下发前，逐单位记录 watcher / objguid / objType / objTypeId /
      camp / masterguid（debug 级别）
- [x] 1.3 抽出 `resolveObjTypeId(GameUnit)` 供日志复用（英雄取 heroTypeId，NPC 取 npcTypeId）

## 2. 定向测试

- [x] 2.1 新增 `WildMonsterAppearVisibilityTest`：野怪注册后应出现在观察者的 GOAppear 中，
      且 `objTypeId` 正确、`masterguid` 已知为 0（显式锁定缺口）

## 3. 验证

- [x] 3.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 3.2 全模块：`mvn test`
- [x] 3.3 `openspec validate fix-wild-monster-client-invisible` 通过

## 4. 收尾

- [x] 4.1 提交（不 push）；本 change 保持活动，等联调日志定位断点后再开后续 change

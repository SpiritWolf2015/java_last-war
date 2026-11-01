## 1. 配置源

- [x] 1.1 新增 `scene-server/src/main/resources/guide/SS_userHero.xml`（与 C++ 原件一致：mapid=1000 → 19999）
- [x] 1.2 新增 `config/UserHeroConfigManager`（`@Component`）：classpath XML 装载，
      `getUserHeroIdByMapId(mapId)` 未配置返回 0（对齐 C++ `GetUserHeroIdByMapId`）

## 2. 分配侧接入

- [x] 2.1 `UnitConfigManager` 新增 `getHeroConfigByTypeId(int)`
- [x] 2.2 `BattleHeroTypeAssigner`：注入 `UserHeroConfigManager`；新增 `assign(seed, users, mapId)` 重载，
      两参版本委托它；真人未选英雄时先取地图默认英雄（校验单位配置存在性），机器人跳过该分支
- [x] 2.3 生产调用点 `BattleService.java:894` 传入 `battle.getMapId()`
- [x] 2.4 修正 `DEFAULT_HERO_TYPE_ID` 的注释措辞（不再称为地图默认英雄）

## 3. 测试

- [x] 3.1 新增 `BattleHeroTypeAssignerMapDefaultTest`（4 用例：配置装载 / 真人用地图默认英雄 /
      无单位配置回退池 / 机器人不占用）
- [x] 3.2 既有 `BattleHeroTypeAssignerTest`、`BattleServiceHeroVarietyBootstrapTest` 适配新构造器并全部通过

## 4. 验证

- [x] 4.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 4.2 全模块：`mvn test`（scene-server 1021、central-server 130，全绿）
- [x] 4.3 `openspec validate align-default-hero-id-with-cpp` 通过

## 5. 收尾

- [x] 5.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`（C++ 配置/取用/调用点行号、
      「19999 不在机器人池内属正常」的结论、以及「需 CS 补发单位配置才真正生效」的前置）
- [x] 5.2 复核后提交（不 push）并归档

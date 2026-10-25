## 1. GOAppear.masterguid 对齐 C++（英雄所属玩家 userGuid）

- [x] 1.1 `BattleService.bootstrapBattleWorldIfNeeded` 构造 `GOAppear.AppearInfo` 时补
      `.setMasterguid(playerGuid)`（`BattleService.java:820-830`），对齐
      C++ `SSBattle.cpp:375/380` 传给 `AddHero` 的 `rsMasterGUID`
- [x] 1.2 同一循环里创建 `Hero` 之后（`BattleService.java:883` 附近）补
      `heroUnit.setMasterGuid(playerGuid)`，对齐 C++ `CSSHero` 构造参数 `sMasterGUID`
      （`SSGameObject.cpp:24`），使 `SightNotifyService.buildAppearInfo:537` 路径同步正确
- [x] 1.3 确认 `playerGuid = u.getUserId()`：真人应为 1（本局日志 `userId=1`），
      AI 应为 900000002..900000006，且需与 CS 下发的 `UserBaseInfo.guid` 同源

## 2. 新增 HeroBirthConfigManager（读 SS_HeroBirthConfig.xml）

- [x] 2.1 新增 `scene-server/.../sceneserver/config/HeroBirthConfigManager.java`：
      静态单例 + 私有构造里加载，与 `CommonWildMonsterConfigManager` 同款，
      `BattleService` 用 `@Autowired(required = false)` 注入、缺省取 `getInstance()`
- [x] 2.2 解析字段对齐 `SSCfgMgrExt.cpp:15-80`：`MapID` 属性、`Camp` 文本、
      `HeroBirthCoordinates` 文本按 `x,y,z` 拆分、`Orientation` 文本按 `x,y,z` 拆分
- [x] 2.3 以 `(mapId, camp)` 为 key 建索引；提供
      `HeroBornPos getHeroBornPos(int mapId, int camp)`（含 bPos 与 bPosDir）
- [x] 2.4 查不到配置时 `warn` 日志 + 回退（先回退 mapId 1001 的同 camp，再 camp 1，
      最后是内置的 C++ conf 常量），SHALL NOT 静默返回 0
- [x] 2.5 复用现有 `Vector3` 类型承载 bPos / bPosDir，以便直接喂给
      `BattleMath.calcAngleRadTimes10000(Vector3)`（`BattleMath.java:19`）

## 3. BattleService 出生点 / 朝向改为读配置

- [x] 3.1 `BattleService` 注入 `HeroBirthConfigManager`
- [x] 3.2 遍历 `battle.getBattleUsers()` 前按 `u.getPosition()`（座位号）升序排列，
      保证「第 i 个英雄落在哪个方位」可复现（C++ 用 `m_asBattleUserInfo` 数组下标）
- [x] 3.3 替换 `calcSpawnX / calcSpawnZ / calcSpawnAngle`（原 `BattleService.java:930-942`）
      为 `calcHeroSpawn(mapId, camp, index)`：出生点 = `bPos + (cos(bornAngle), 0, sin(bornAngle)) * 200`，
      `bornAngle = ((i / 2) % 3) * (2π / 3)`；朝向 = `BattleMath.calcAngleRadTimes10000(bPosDir)`；
      返回 `{x, y, z, angle}`，y 也取自配置（原来是写死 0）
- [x] 3.4 确认 `heroUnit.setPosX/Y/Z` 与 `session.initHeroRuntime(objGuid, camp, heroTypeId, x, z, angle)`
      用的是同一组出生点/朝向
- [x] 3.5 在 `[BATTLE_BOOTSTRAP]` 日志里补 `masterGuid` 与出生点，便于下次联调直接从日志核对

## 4. 定向单测

- [x] 4.1 新增 `scene-server/src/test/.../battle/service/BattleServiceHeroAppearNotifyTest.java`
- [x] 4.2 断言 bootstrap 下发的 `GOAppear` 每个 `AppearInfo` 的 `masterguid` 等于对应玩家
      `userId`，且 6 个英雄两两不同、均 > 0
- [x] 4.3 断言真人英雄（userId 与 `UserBaseInfo.guid` 相同）的 `masterguid` 能被客户端
      `IsLocalPlayer` 匹配（即等于真人 userId，不为 0、不等于 objguid）
- [x] 4.4 断言 `Hero.getMasterGuid() == Hero.getUserId()`（经 `session.registerUnit` 捕获）
- [x] 4.5 断言出生点：mapId 1001 / camp 1 落在 `(7069, *, 10018)` 半径 200 的环上，
      camp 2 落在 `(23263, *, 9949)` 半径 200 的环上；`i=0,1` / `i=2` / `i=4,5` 方位按
      `((i/2)%3)` 分组一致
- [x] 4.6 断言朝向是 `atan2(dirZ, dirX) * 10000` 量纲（camp 1 的 `1,0,0` → 0；
      camp 2 的 `-1,0,-0.2` → 约 -29400）
- [x] 4.7 `HeroBirthConfigManagerTest`：mapId 1001 两组配置解析正确；
      未知 `(mapId, camp)` 走回退且不返回零坐标

## 5. 回归

- [x] 5.1 `mvn -pl scene-server test` 通过（935 个用例）
- [x] 5.2 全量 `mvn test` BUILD SUCCESS
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 5.4 重启 all-in-one（dev-all-in-one）+ Unity 客户端实测：进战斗场景后
      自己的英雄与 5 个 AI 英雄均出现在各自泉水起始点
- [x] 5.5 核对新日志：`[BATTLE_BOOTSTRAP] hero` 的 `masterGuid` 为 1 / 900000002..900000006，
      均 > 0 且互不相同；出生点为 `(7269,5971,10018)` / `(23463,5971,9949)` 一带，
      angle 为 0 / -29441

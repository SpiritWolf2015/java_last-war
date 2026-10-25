## 1. 新增配置类

- [x] 1.1 新增 `scene-server/.../sceneserver/config/BattlePhaseDurationConfig.java`：`@Value` 读取
      `lastwar.battle.phase.select-hero-seconds`(默认 60) / `select-rune-seconds`(默认 10) /
      `loading-seconds`(默认 10)，对齐 C++ `SSBattle.h:145-147`
- [x] 1.2 暴露 `DEFAULT_SELECT_HERO_MS` / `DEFAULT_SELECT_RUNE_MS` / `DEFAULT_LOADING_MS` 常量与毫秒 getter
- [x] 1.3 非法值（<= 0）回退默认值并 `logger.warn`，沿用 `MatchAiFillWaitConfig` 的校验风格

## 2. deadline 计算点接入配置

- [x] 2.1 `BattleService` 注入配置，替换 `:149` / `:314` / `:426` / `:441` / `:459` 的常量用法
- [x] 2.2 `BattleMessageService:62-63` 改读配置：选英雄 deadline = now + 英雄时长，
      选符文 deadline = now + 英雄时长 + 符文时长（保持原叠加语义）
- [x] 2.3 `BattleEntryAppService:139` 改读配置
- [x] 2.4 移除 `BattleService` 的 `SELECT_HERO_DURATION_MS` / `SELECT_RUNE_DURATION_MS` /
      `LOADING_DURATION_MS` 三个静态常量，默认值集中到配置类

## 3. dev 联调 profile 覆盖

- [x] 3.1 `all-in-one/src/main/resources/application-dev-all-in-one.yml` 新增
      `lastwar.battle.phase.select-hero-seconds=1` / `select-rune-seconds=1` / `loading-seconds=1`

## 4. 单测

- [x] 4.1 配置默认值对齐 C++：60 / 10 / 10 秒与毫秒换算正确
- [x] 4.2 非法值（0 / 负数）回退默认值
- [x] 4.3 `BattleStateDurationTest` 改造：断言配置类的默认常量，并覆盖「配置生效」用例，
      不再断言 `BattleService` 静态常量（加载项由 15 秒纠正为 C++ 的 10 秒）
- [x] 4.4 一致性：`BattleMessageService` 预写的符文 deadline SHALL 等于
      「选英雄时长 + 选符文时长」的配置值之和

## 5. 回归

- [x] 5.1 `mvn -pl scene-server test` 通过
- [x] 5.2 全量 `mvn test` BUILD SUCCESS
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 5.4 重启 all-in-one（dev-all-in-one）+ Unity 客户端实测：建队 → 匹配 → 选英雄 → 选符文 →
      加载 → 进 SceneServer 战斗场景，战前等待应在数秒内结束

## 1. HeroBirthConfigManager 改为 Spring bean

- [ ] 1.1 类上加 `@Component`（`org.springframework.stereotype.Component`）
- [ ] 1.2 构造函数由 `private` 改 `public`，保留其中的 `load()` 调用
- [ ] 1.3 删除 `private static final HeroBirthConfigManager INSTANCE` 与
      `public static HeroBirthConfigManager getInstance()`
- [ ] 1.4 解析逻辑、常量（`RESOURCE`、`DEFAULT_MAP_ID`、`DEFAULT_CAMP`、`BUILTIN_FALLBACK`）、
      `getHeroBornPos` 的回退顺序与 warn 文案保持原样

## 2. 调用点改造

- [ ] 2.1 `BattleService.java:48-49` 字段缺省值
      `HeroBirthConfigManager.getInstance()` → `new HeroBirthConfigManager()`，
      `@Autowired(required = false)` 保留（对齐同类的 `BattlePhaseDurationConfig` 写法）
- [ ] 2.2 `HeroBirthConfigManagerTest` 里 3 处 `getInstance()` 改为 `new HeroBirthConfigManager()`
- [ ] 2.3 全仓库确认不再有 `HeroBirthConfigManager.getInstance()` 引用

## 3. 回归

- [ ] 3.1 `mvn -pl scene-server test` 通过
- [ ] 3.2 全量 `mvn test` BUILD SUCCESS
- [ ] 3.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 3.4 重启 all-in-one：日志仍有 `[HeroBirthCfg] loaded mapCount=...`，
      Unity 客户端进战斗后英雄仍出现在泉水起始点

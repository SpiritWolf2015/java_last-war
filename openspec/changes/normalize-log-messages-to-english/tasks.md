## 1. 前置检查

- [x] 1.1 检索 `src/test` 下是否存在断言/匹配日志文本的代码（含中文日志断言），若有先改断言
- [x] 1.2 复扫确认基线：中文日志消息 216 行 / 30 文件（用反引号内脚本口径：
      仅统计 `log|logger|LOGGER|LOG.{trace|debug|info|warn|error|fatal}(` 的字符串字面量含中文）

## 2. common（4 文件，约 42 行）

- [x] 2.1 `CaffeineCacheService`（21）：缓存读写/删除/序列化的 info/warn/error
- [x] 2.2 `SQLiteDataAccessService`（16）：数据访问失败与执行信息
- [x] 2.3 `EnvironmentUtils`（4）、`DataAccessManager`（1）
- [x] 2.4 `mvn -pl common test`

## 3. central-server（1 文件）

- [x] 3.1 `MatchmakingService:362` 的 "开始匹配" 改为英文
- [x] 3.2 `mvn -pl central-server -am test`

## 4. scene-server 第一批：单位与战斗主流程

- [x] 4.1 `gameobject/unit`：`GameUnit`(22)、`Hero`(14)、`NPC`(5)
- [x] 4.2 `battle`：`BattleService`(9)、`VirtualThreadBattleMessageHandler`(5)、`BattlePhaseAppService`(5)、`BattleHeroTypeAssigner`(2)

## 5. scene-server 第二批：技能 / 属性 / buff / effect

- [x] 5.1 `skill`：`SkillManager`(16)、`Skill`(6)、`SkillEffectFactory`(2)、`SkillConfigManager`(5)
- [x] 5.2 `attribute`：`HeroAttribute`(8)
- [x] 5.3 `buff` / `effect`：`AttributeModificationRecord`(11)、`BuffInstance`(5)、`BuffEffect`(5)、
      `StatusEffectManager`(5)、`StatusEffect`(4)、`BuffManager`(3)、`DamageEffect`(3)、`DebuffEffect`(2)、`HealEffect`(2)

## 6. scene-server 第三批：其余（移动 / 道具 / AI）

- [x] 6.1 `move`：`MoveManager`(10)
- [x] 6.2 `goods`：`GoodsUseSystem`(18)、`GoodsManager`(4)
- [x] 6.3 `ai`：`AIController`(2)
- [x] 6.4 `mvn -pl scene-server test`

## 7. 收尾与验收

- [x] 7.1 抽查含 2 个以上 `{}` 的消息：占位符个数与参数个数一致、顺序未变
- [x] 7.2 清理消息里的前导空格，统一 `key={}` 风格（不改级别、不改埋点位置）
- [x] 7.3 面向运维的异常消息同步改为英文（仅说明文字，不改异常类型）
- [x] 7.4 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 7.5 全量 `mvn test` BUILD SUCCESS
- [x] 7.6 复扫确认中文日志消息 = 0（含多行拼接语句与面向运维的异常消息）
- [x] 7.7 启动 all-in-one 观察启动期日志：无中文模板、无乱码、参数填充正确；战斗内日志待联调复验

## 8. 已知例外（本次不改，记录备查）

- [x] 8.1 `GoodsUseSystem:58` 传给 `notifyPurchaseFailed` 的 reason 字符串：监听器回调参数，非日志消息模板
- [x] 8.2 `MoveManager#getMoveSummary` / `GoodsManager#getGoodsSummary` / `SkillManager#getSkillsSummary` 的摘要文本：
      非日志输出，且 `MoveManagerTest` 对“移动中”/“未移动”有断言
- [x] 8.3 配置数据自带的中文（技能名、任务名等）与 Hibernate `EntityPrinter` 输出：非本仓库日志模板
- [x] 7.7 启动 all-in-one 观察启动期与一场战斗日志：无中文、无乱码、参数填充正确

## 1. 配置承载

- [x] 1.1 新增 MatchAiFillWaitConfig：读取 central.match.ai-fill-wait-seconds-min/max，默认 10/30
- [x] 1.2 校验并回退：min < 1 或 max < min 时回退 10/30 并 warn

## 2. 透传链路

- [x] 2.1 MatchMgr 新增带 MatchAiFillWaitConfig 的构造器（保留单参构造器），getOrCreateList 透传给 MatchListNomal
- [x] 2.2 MatchListNomal 新增带等待区间的构造器（保留单参），addOneTeam 透传给 MatchRoomNomal
- [x] 2.3 MatchRoomNomal 新增带等待区间的构造器（保留现有构造器），initTimeLadder 用配置区间替代 randInt(10, 30)

## 3. 配置文件

- [x] 3.1 central-server application.yml 增加 central.match 配置段（10 / 30）
- [x] 3.2 all-in-one application-dev-all-in-one.yml 增加同一配置段（联调默认 2 / 4）

## 4. 测试与验证

- [x] 4.1 新增测试：区间 1/1 时快速补 AI 开局（断言补 5 个 AI）
- [x] 4.2 新增测试：未配置时 2 秒内不开局，保持 C++ 原件行为
- [x] 4.3 mvn -pl central-server test 全量通过（60 个用例）
- [x] 4.4 全量 mvn install -DskipTests 成功
- [ ] 4.5 重启 all-in-one 实测：单人开始匹配约 2~4 秒内进入战斗

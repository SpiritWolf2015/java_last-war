## 1. 查找与候选

- [x] 1.1 MessageHandlerManager 新增 findHandler(messageId, candidates)：按候选顺序返回首个命中
- [x] 1.2 ServerSession 用有序候选列表替换 INBOUND_PEER 单一映射（Scene → GS,CS；Central → GS,SS；其余 GC）
- [x] 1.3 ServerSession 的 submitMessage / processMessage 统一走候选查找，未命中日志带候选列表

## 2. 测试

- [x] 2.1 新增单测：首选命中时不回退到后续候选
- [x] 2.2 新增单测：首选未命中时回退到 CS（16500 CreateBattle 场景）
- [x] 2.3 mvn -pl common test 通过（39 个用例）
- [x] 2.4 mvn -pl central-server(61) / scene-server(909) test 通过

## 3. 逐跳验证（重启后单人匹配）

- [x] 3.1 全量 mvn install -DskipTests 完成
- [x] 3.2 第二跳：scene 出现 CreateBattleResponse success=true
- [x] 3.3 第三跳：16386 不再被 ignored，BattleSession 接受并进入战斗（battleId=1792828771403）
- [ ] 3.4 第四跳：加载完成 16520 ——已进选英雄 UI，卡在账号无英雄，由后续 change 处理

## MODIFIED Requirements

### Requirement: 入站连接 SHALL 按本服务器类型的发送方候选列表查找

ServerSession 处理的入站连接 SHALL 按本服务器类型取得有序的发送方候选列表，并按顺序查找首个命中的
handler：Gate / Login / Balance / RobotClient → GC；CentralServer → GS 然后 SS；
SceneServer → GS 然后 CS。首选发送方未命中时 SHALL 继续按后续候选查找，SHALL NOT 直接判定为无 handler。

（修订原因：SceneServer 的监听端口同时接 GateServer（GSToSS，GS 语义）与 CentralServer
（CSToSS，CS 语义），all-in-one 下二者甚至复用同一条 TCP 连接；单一静态映射使 peer=CS 的
handler 全部不可达，CSToSS.CreateBattle(16500) 到达即被丢弃。）

#### Scenario: GateServer 入站按 GC 分发

- **WHEN** 客户端连入 GateServer 并发送 GCToCS.AskLogin(8193)
- **THEN** SHALL 以 peer=GC 查表并路由到 SimpleLoginHandler

#### Scenario: SceneServer 入站 GS 消息按 GS 分发

- **WHEN** GateServer 连入 SceneServer 并发送 GSToSS.AskRegiste(16386)
- **THEN** SHALL 以 peer=GS 查表并路由到 GateServerHandler

#### Scenario: SceneServer 入站 CS 消息回退到 CS 分发

- **WHEN** CentralServer 向 SceneServer 发送 CSToSS.CreateBattle(16500)
- **THEN** SHALL 在 GS 表未命中后回退到 peer=CS 查表，并路由到 CreateBattleHandler

#### Scenario: 首选命中时不回退

- **WHEN** 某 msgId 在首选 peer 与其它候选 peer 下都存在 handler
- **THEN** SHALL 使用首选 peer 的 handler，SHALL NOT 使用回退候选中的同名 handler

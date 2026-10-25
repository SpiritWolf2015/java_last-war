## MODIFIED Requirements

### Requirement: 入站连接 SHALL 按服务器类型的发送方候选列表查找
ServerSession 处理的入站连接 SHALL 优先使用监听端口固定的 `MessagePeer`；其次使用连接在
`AskRegiste` 阶段登记到的 `MessagePeer`；两者都没有时 SHALL 按本服务器类型取得有序的发送方
候选列表，并按顺序查找首个命中的 handler：Gate / Login / Balance / RobotClient → GC；
CentralServer → GS 然后 SS；SceneServer → GS 然后 CS。首选发送方未命中时 SHALL 继续按后续
候选查找，SHALL NOT 直接判定为无 handler。

#### Scenario: 端口已固定时不再查候选
- **WHEN** 连接落在固定了发送方的监听端口上（如 CentralServer 的 GSPort 固定 GS）
- **THEN** SHALL 直接按固定值查表，SHALL NOT 再遍历候选列表

#### Scenario: 端口未固定且连接已登记
- **WHEN** 连接所在端口没有固定发送方，但该连接在 `AskRegiste` 阶段登记了 `MessagePeer`
- **THEN** SHALL 按登记值查表，SHALL NOT 回退候选

#### Scenario: 端口未固定且连接未登记
- **WHEN** 连接所在端口没有固定发送方且未登记
- **THEN** SHALL 按候选列表查找，行为与分端口改造前一致

（修订原因：候选列表只能表达"这个端口可能来哪些发送方"，无法表达"这条连接的对端是谁"；8194 在
GS→CS 与 SS→CS 两个方向字段布局完全相同，单端口上不可区分——实测补一个 peer=GS 的 8194 handler
会抢走 SceneServer 的登记请求。对齐 C++ 的 SSPort / GSPort 双端口。）

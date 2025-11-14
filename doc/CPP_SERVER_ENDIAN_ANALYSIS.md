# C++ 服务器网络字节序分析

## 结论先行
当前 C++ 服务器端网络通讯模块（位于 `Share/Net` 与各 Server Session 实现）在封包读写时 **未做显式大小端转换**，直接使用宿主机器的字节序（Windows/x86 平台上的小端序）。这与此前调整为大端序的 Java 网关不同，是导致跨平台通信错位的根因之一。

## 关键代码路径

### 1. 网络消息头结构
- `SNetHeader` 仅包含 `int size` 与 `int type` 两个字段，无任何字节序宏或转换逻辑。
- 在包解析时直接按 `int` 的内存布局读取，默认沿用宿主字节序。

### 2. 收包路径
- `INetSession::OnRecv`（`Share/Net/INetSession.cpp`）将输入缓存直接转换为 `SNetHeader*`，随后把 `type` 作为消息 ID 分发，无 `ntohl` 等转换；长度字段同样直接使用。

### 3. 拆包逻辑
- `INetSessionMgr::ParsePacket`（`Share/Net/INetSessionMgr.cpp`）读取首个 `int` 判断整包长度，同样没有网络字节序到主机字节序的转换。

### 4. 发包路径
- `INetSessionMgr::SendMsgToSession` 在填充包头时，通过 `memcpy` 将 `int` 长度与消息 ID 写入缓冲区；随后 `INetSession::Send` 直接把缓冲发送到套接字，不调用 `htonl/htons`。

## 影响与建议
1. **协议层定位**：C++ 服务器所有会话模块都继承 `INetSession`，因此统一沿用小端序；Unity 客户端若使用 `BitConverter`（默认小端）读取将保持一致。
2. **跨语言互通**：Java 网关或其他语言实现若期望兼容，需在同一字节序上对齐（要么统一使用小端，要么双方约定大端并增加显式转换）。
3. **改造策略**：
   - 若要切换到大端序，应在 `INetSessionMgr` 构包和 `INetSession::OnRecv`/`ParsePacket` 解包处新增 `htonl/ntohl` 或通用字节序转换工具，并同步调整客户端。
   - 若维持现状，其他语言（如 Java、Go）也必须明确以小端方式读写消息头。

---
*本说明旨在为后续协议统一提供依据，建议与 Unity、Java 网关团队同步确认字节序约定后再实施修改。*

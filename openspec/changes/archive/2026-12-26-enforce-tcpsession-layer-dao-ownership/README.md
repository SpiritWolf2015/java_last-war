# enforce-tcpsession-layer-dao-ownership

把 TCP 会话级（`TcpSession*`）四层契约补到调用级单向、dao 完全拥有 pojo 所有权、类 DB 语句式增删改查访问模式：建立 service / pojo 层、把 controller 手里的会话状态收进 dao、加 CI 硬门禁与执行点，并逐批销项至零。

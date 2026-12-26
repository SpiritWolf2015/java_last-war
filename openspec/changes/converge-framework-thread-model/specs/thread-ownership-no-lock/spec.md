# Spec Delta

## ADDED Requirements

### Requirement: 框架执行器 SHALL 收敛到单 owner 命令通道

Netty 连接、Nacos 订阅回调、心跳与重连执行器 SHALL 收口到单 owner 命令通道；跨线程写 SHALL 经具名命令投递，业务运行态 SHALL 由唯一 owner 线程串行读写，SHALL NOT 依赖锁、volatile、原子类或并发容器兜底。收口后对应基线条目 SHALL 按 STALE 逐批销项，SHALL NOT 用降级容器压住真实越界写入。

#### Scenario: S5 框架线程收敛 SHALL 可回归

- **WHEN** 逐文件复核 16 个框架耦合文件的并发 API、owner 线程与命令投递点，并恢复任一已收口的并发保护
- **THEN** 目标文件 SHALL 零并发保护、对应基线条目 SHALL 已销项；恢复并发保护 SHALL 报 `VIOLATION MISSING` 或 `STALE` 并 FAIL，字节级恢复后 GREEN
- **AND THEN** 其余框架 command 通道 / 生命周期条目 SHALL 合法保留，`check_all.py` 全 14 步与全库测试 SHALL 通过

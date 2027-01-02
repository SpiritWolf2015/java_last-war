# Spec Delta

## ADDED Requirements

### Requirement: 在册 pojo 的 copy-on-write 容器 SHALL 经无契约存储承接

同时登记在第 3 步契约作用域基线中的 pojo SHALL NOT 直接改动契约声明；
以复制整张表 → 修改副本 → 整体替换字段为访问形态的持有者，
SHALL 把容器收敛到无契约具名存储接口，由编译期图按同一 owner 线程提供，
copy-on-write 语义与所有公开方法签名 SHALL 保持不变。
达成无跨族引用后 SHALL 销项。

#### Scenario: S31 copy-on-write 配置表存储 SHALL 可回归

- **WHEN** 回添持有者的具体 pojo Map 字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  无契约存储与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

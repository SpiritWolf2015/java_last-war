# Spec Delta

## ADDED Requirements

### Requirement: 两层运行期工厂链 SHALL 逐级传窄接口字段名

@BattleScope 大扇入 service 收口时，每层运行期工厂 SHALL 注入窄接口并把
字段名传给下一层运行期对象，SHALL NOT 在 main 里 `new` 三族实例；
断言源码形态的语义锁 SHALL 随 `static` 去留同步更新签名字符串。

#### Scenario: S22 工厂链实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让工厂创建点重新出现
  `new` 三族实例，或让语义锁断言残留 `public static`
- **THEN** 第 19 步 / 第 18 步 SHALL 报对应违规，语义锁 SHALL FAIL，
  形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

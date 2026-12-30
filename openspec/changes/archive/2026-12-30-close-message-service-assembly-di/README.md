# close-message-service-assembly-di（里程碑 B / M2-5 第十八个子批）

`BattleMessageService` 与 `BattleMessageRoutingService` 补 `@Inject` 有参构造，
各建一个 `@Component.Builder` + `@BindsInstance` 子图，显式工厂改 provision 转发；
单轨基线 18 → 16，逐条论证见 design.md。

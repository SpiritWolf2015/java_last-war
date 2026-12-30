# close-connector-assembly-di（里程碑 B / M2-5 第十七个子批）

`GateServerConnector` 与 `SceneCfgSyncService` 补 `@Inject` 有参构造，
经 `@Component.Builder` + `@BindsInstance` 子图 provision 转发；
单轨基线 20 → 18，gate 侧清零，逐条论证见 design.md。

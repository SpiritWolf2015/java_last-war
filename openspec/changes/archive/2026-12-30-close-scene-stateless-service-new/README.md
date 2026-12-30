# close-scene-stateless-service-new（里程碑 B / M2-5 第十四个子批）

`NavigationService` 的只读寻路器委托 `new` 改编译期图注入，
`SceneFunctionSwitchManager.allEnabled()` 按 A9 迁到单测夹具；
基线 28 → 26。另 2 条注入尝试被 J10 只减不增基线阻断并回退，
逐条论证见 design.md。

# Tasks（里程碑 B / M2-5 第十四个子批）

- [x] 1.1 逐条复核 4 条 C 类构造边的上下文与契约声明，按第九批四条判据确认
  SHALL NOT 登记具名例外（design Context）。
- [x] 1.2 `AStarPathFinder` 补 `@Inject` 无参构造，`NavigationService` 的 6 参构造
  升为唯一 `@Inject` 并删除 5 参委托构造；测试夹具按新签名适配。
- [x] 1.3 `allEnabled()` 按 A9 迁到单测夹具，5 个调用点改名；定向测试通过。
- [x] 1.4 复核另 2 条注入尝试被第 14 步 J10 阻断的实证结论并回退改动
  （design D3），基线销 2 条（28 → 26）。
- [x] 1.5 主 spec 新增 S28 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

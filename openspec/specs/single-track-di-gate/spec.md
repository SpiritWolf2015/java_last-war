# single-track-di-gate Specification

## Purpose

约定三族 DI 单轨门禁的可判定性：Process*/TcpSession* 的 controller/service/dao 手写 new 构造边由全库扫描检出，存量以只减不增基线逐批销项至零。

## Requirements

### Requirement: 三族手写 new 构造边 SHALL 可判定并逐批销项

`check_di_single_track.py` SHALL 按 implements 识别 `Process*` / `TcpSession*` 的 controller / service / dao 六类契约并全库检出 `new <Type>(` 构造边；存量 SHALL 由只减不增基线登记，未登记构造边与 STALE 均 SHALL 阻断，SHALL NOT 追加新违规放行；销项至零后 SHALL 转纯全量硬门禁。

#### Scenario: S12 单轨判据 SHALL 具名真红

- **WHEN** 运行 `--self-test` 并人为制造未登记构造边或残留 STALE 基线条目
- **THEN** 具名真红用例 SHALL 检出违规，恢复后 GREEN

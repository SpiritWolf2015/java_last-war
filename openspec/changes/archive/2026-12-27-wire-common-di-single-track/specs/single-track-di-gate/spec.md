# Spec Delta

## ADDED Requirements

### Requirement: 按运行期形态选择的显式装配工厂 SHALL 走有限具名例外

`check_di_single_track.py` SHALL 提供有限具名的 `NAMED_ASSEMBLY_FACTORIES` 例外集合，
仅精确登记「按运行期部署形态 if/else 选择实现」的显式装配工厂文件与被构造类型；
集合 SHALL 只减不增、SHALL NOT 扩成可扩充豁免清单，形态由 `DiSingleTrackContractTest` 锁定。

#### Scenario: S13 有限具名例外 SHALL 可回归

- **WHEN** 人为向例外集合追加新文件或新类型
- **THEN** 语义锁与第 18 步 SHALL 同时 FAIL

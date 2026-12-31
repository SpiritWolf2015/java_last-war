# milestone-eliminate-static-layer-methods（里程碑）

把三族 controller/service/dao 类里的 `static` 方法逐批改为实例方法 + 编译期 DI 注入，
使作用域内实例不再被静态调用绕过 DI。全库实测 88 类 795 处存量，
由 `check_static_layer_methods.py`（第 19 步）只减不增基线逐批销项。
本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档。

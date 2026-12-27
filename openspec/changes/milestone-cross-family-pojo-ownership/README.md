# milestone-cross-family-pojo-ownership（里程碑）

把「dao 完全拥有 pojo 所有权、类 DB 语句式增删改查」从单族推广到三族交叉：
堵住 ProcessService 直接查/写 InBattlePojo、dao 把 pojo 返回给上层等跨族外泄。
本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档，全部完成后同步主 spec 并归档本 change。

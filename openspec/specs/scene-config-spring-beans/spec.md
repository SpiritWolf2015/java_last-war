# scene-config-spring-beans Specification

## Purpose

scene-server 里“进程内只需要一份”的配置管理器 / 计算器，其生命周期 SHALL 由编译期 DI 对象图的根组件构造并持有；
业务对象 DI 迁移后 Spring 容器 SHALL NOT 再持有、扫描或注入业务单例（Spring Boot 仅保留为启动壳，负责启动、配置与外部集成），
配置值由启动壳读取后以普通配置对象传入图。SHALL NOT 使用 `private static final X INSTANCE = new X();` +
`public static X getInstance()` 这类手写 Java 原始进程级单例，SHALL NOT 出现第二套单例入口。

边界：每战斗 / 每单位一份的对象（`BattleSession` 及其 new 出来的 service、`NPC`、`Skill`、`SkillManager`、
robot 行为树节点）不属于进程级单例，SHALL 保持 `new`，通过构造参数或从 `BattleSession` 上取得依赖。

## Requirements

### Requirement: 配置解析行为 SHALL 保持不变（本次不改）

本次只改生命周期归属与获取方式，SHALL NOT 改变任何类的解析结果、回退顺序或告警文案；
DI 迁移后进程级配置由图根组件在构建期创建，加载与告警日志 SHALL 集中在该构建阶段。

#### Scenario: HeroBirthConfigManager 解析结果不变
- **WHEN** 迁移完成后查询 (1001, 1) 与 (1001, 2)
- **THEN** 出生点与朝向 SHALL 与改造前一致（7069,5971,10018 / 1,0,0；23263,5971,9949 / -1,0,-0.2）

#### Scenario: 解析与告警文案不变
- **WHEN** 迁移完成后触发一次配置加载
- **THEN** 解析结果、回退顺序与告警文案 SHALL 与迁移前一致
- **AND** SHALL NOT 出现重复的加载 / 告警日志

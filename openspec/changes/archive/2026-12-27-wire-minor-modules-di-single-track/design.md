# Design

## Context

M2-3 已建立「每模块一个编译期子图、显式工厂只做 provision 转发」形态并在
central / scene 验证。本批把同一形态应用到其余 5 个模块，SHALL NOT 改判据或
扩 `NAMED_ASSEMBLY_FACTORIES`。

## Decisions

### D1 复用 M2-3 形态

无参类补 `@Inject` 无参构造 + `@Singleton`，component 暴露 provision 方法，
装配文件/启动壳改 `component.xxx()`；codec / 运行期值不经图锚点。
`@BindsInstance` 运行期值与字段级 `@Inject` 形态 SHALL 留后续子批论证。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足；不新增 Spring 注解、不新增业务单例、不改消息 ID / 线格式。

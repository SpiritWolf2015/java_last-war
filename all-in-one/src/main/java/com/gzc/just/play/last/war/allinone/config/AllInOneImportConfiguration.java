package com.gzc.just.play.last.war.allinone.config;

/**
 * all-in-one 各模块显式装配清单的历史登记类。
 *
 * <p>去 Spring Boot 后各模块由手写 {@code main()} 读 XML 配置、由编译期 DI 图装配，
 * 组件扫描、自动配置与按名查找等容器机制已全部移除，本类不再承担注册职责。
 * 当前保留为空壳，待 all-in-one 真实多服启动链路 change 统一清理；
 * SHALL NOT 在本类重新引入容器扫描或第二套装配入口。
 */
public class AllInOneImportConfiguration {
}

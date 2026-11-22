package com.gzc.just.play.last.war.common.config;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 部署形态枚举：all-in-one 单进程（SQLite + Caffeine）与多进程集群（MySQL + Redis）。
 *
 * <p>两种形态是一开始做 all-in-one 模块时就定好的项目架构；去掉的只是 Spring 的条件装配
 * 隐式切换。本枚举只做显式标识，集群侧的 MySQL / Redis 实现登记后续 change（见 design 决策 3）。
 */
public enum DeploymentMode implements ProcessPojo {
    /** all-in-one 单进程：SQLite + Caffeine。 */
    ALL_IN_ONE,
    /** 多进程集群：MySQL + Redis（本轮不实现）。 */
    CLUSTER
}

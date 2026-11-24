package com.gzc.just.play.last.war.sceneserver.bootstrap;

/**
 * 场景服务器启动壳配置：承载进程级构造参数，SHALL NOT 由业务类直接读启动配置。
 *
 * <p>进程级配置值从 {@code BattleSessionRuntimeFactory} 上移到启动壳配置类，
 * 由图入口以普通配置对象传给战斗装配流程。
 */
public class SceneProcessConfig {

    /** 动态单位 objguid 起点（对齐 C++ SSKernelCfg.xml 的 MiniBattleObjNum）。 */
    private long miniBattleObjNum;

    /** 兼容历史测试：单测直接 new 本类时保持默认 0。 */
    public SceneProcessConfig() {
    }

    /**
     * 由启动壳从 {@code ServerConfig.xml} 精确注入。
     *
     * @param miniBattleObjNum 动态单位 objguid 起点
     */
    public SceneProcessConfig(long miniBattleObjNum) {
        this.miniBattleObjNum = miniBattleObjNum;
    }

    /**
     * 查询动态单位 objguid 起点。
     *
     * @return objguid 起点
     */
    public long getMiniBattleObjNum() {
        return miniBattleObjNum;
    }
}

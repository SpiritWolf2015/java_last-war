package com.gzc.just.play.last.war.common.share.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
/**
 * All-in-One模式配置类
 * 根据环境自动选择数据源和缓存实现
 */
public class AllInOneConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneConfig.class);

    private String activeProfile;

    /**
     * 环境检测Bean
     */
    public EnvironmentDetector environmentDetector() {
        LOGGER.info("Current active profile: {}", activeProfile);

        EnvironmentDetector detector = new EnvironmentDetector();
        detector.setActiveProfile(activeProfile);

        return detector;
    }

    /**
     * 开发环境配置检查
     */
    public DevelopmentConfig developmentConfig() {
        LOGGER.info("Initializing All-in-One development environment configuration");

        DevelopmentConfig config = new DevelopmentConfig();
        config.setDatabaseType("SQLite");
        config.setCacheType("Caffeine");
        config.setSingleProcessMode(true);

        return config;
    }

    /**
     * 生产环境配置检查
     */
    public ProductionConfig productionConfig() {
        LOGGER.info("Initializing production environment configuration");

        ProductionConfig config = new ProductionConfig();
        config.setDatabaseType("MySQL");
        config.setCacheType("Redis");
        config.setSingleProcessMode(false);

        return config;
    }

}

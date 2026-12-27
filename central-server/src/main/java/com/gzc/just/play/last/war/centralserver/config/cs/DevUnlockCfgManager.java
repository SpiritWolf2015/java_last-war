package com.gzc.just.play.last.war.centralserver.config.cs;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;

import com.gzc.just.play.last.war.common.config.cs.CfgXml;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 开发解锁开关配置（移植 C++ {@code CCSCfgMgr::LoadDevUnlockCfg}，
 * {@code CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:341-444}）。
 *
 * <p>从 {@code CSConfig/DevUnlockCfg.xml} 读取 5 个布尔开关；{@code Debug} 为总开关，
 * 关闭时强制关闭其它调试项（原件 {@code :424-433}）。配置缺失、节点缺失或值非法一律记告警
 * 并保持关闭，SHALL NOT 中断启动（原件 {@code :350-357} / {@code :370-392}）。</p>
 */
@Singleton
public class DevUnlockCfgManager implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public DevUnlockCfgManager() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(DevUnlockCfgManager.class);

    private boolean debug;

    private boolean skipGuide;

    private boolean unlockAllHeroes;

    private boolean unlockAllRunes;

    private boolean debugNewUserMaxLevel;

    /** 由启动壳显式调用，启动时读取一次配置。 */
    public void init() {
        Element root;
        try {
            root = CfgXml.loadRoot(CsConfigConsts.DEV_UNLOCK_CFG_PATH);
        } catch (IllegalStateException e) {
            LOGGER.warn("LoadDevUnlockCfg failed, dev unlock switches stay off.", e);
            return;
        }
        debug = readSwitch(root, "Debug");
        skipGuide = readSwitch(root, "SkipGuide");
        unlockAllHeroes = readSwitch(root, "UnlockAllHeroes");
        unlockAllRunes = readSwitch(root, "UnlockAllRunes");
        debugNewUserMaxLevel = readSwitch(root, "DebugNewUserMaxLevel");
        if (!debug) {
            skipGuide = false;
            unlockAllHeroes = false;
            unlockAllRunes = false;
            debugNewUserMaxLevel = false;
        }
        LOGGER.info("DevUnlockCfg: Debug={} SkipGuide={} UnlockAllHeroes={} UnlockAllRunes={} "
            + "DebugNewUserMaxLevel={}.", debug, skipGuide, unlockAllHeroes, unlockAllRunes,
            debugNewUserMaxLevel);
    }

    /**
     * 返回生效的跳过教学开关。
     *
     * @return 是否跳过新手教学
     */
    public boolean isSkipGuide() {
        return skipGuide;
    }

    private boolean readSwitch(Element root, String name) {
        String value = CfgXml.textOf(root, name, null);
        if (value == null) {
            LOGGER.warn("DevUnlockCfg missing {}, keep off.", name);
            return false;
        }
        if (isTrueLiteral(value)) {
            return true;
        }
        if (!isFalseLiteral(value)) {
            LOGGER.warn("DevUnlockCfg invalid {}: {}, keep off.", name, value);
        }
        return false;
    }

    private boolean isTrueLiteral(String value) {
        return "1".equals(value) || "true".equals(value) || "True".equals(value)
            || "TRUE".equals(value);
    }

    private boolean isFalseLiteral(String value) {
        return "0".equals(value) || "false".equals(value) || "False".equals(value)
            || "FALSE".equals(value);
    }
}

package com.gzc.just.play.last.war.sceneserver.config;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadFormatException;
import com.gzc.just.play.last.war.common.config.cs.GoodCPInfo;
import com.gzc.just.play.last.war.common.config.cs.SShopCfg;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * 商店配置（移植 C++ SSCfgMgr::AddShopCfg → m_cShopMap）。
 *
 * 每条 cfg 由 CS 侧用 {@link ConfigPayloadCodec} 编码为 msgpack，解码后是共享 POJO {@link SShopCfg}：
 * eOT + SGoodCPInfo[512]（每项含 goodsID / cpType / cpCost）。
 */
@Singleton
public class ShopConfigManager implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(ShopConfigManager.class);

    /** 配置 payload 编解码器（CS 与 SS 共用，见 ConfigPayloadCodec） */
    ConfigPayloadCodec codec;

    private final Map<Integer, ShopCfg> shopMap = new LinkedHashMap<>();

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    @Inject
    public ShopConfigManager() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    /** 装配期注入配置载荷编解码器（dao 具名入口）。 */
    void configureCodec(ConfigPayloadCodec codec) {
        this.codec = codec;
    }

    public ShopConfigManager(ConfigPayloadCodec codec) {
        this.codec = codec;
    }

    public void loadShopCfgList(CSToSS.NotifyShopCfgList msg) {
        if (msg == null) {
            return;
        }
        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SShopCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SShopCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[ShopConfig] failed to decode ShopCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            ShopCfg cfg = toShopConfig(src);
            if (cfg == null) {
                bad++;
                continue;
            }
            shopMap.put(cfg.eOT, cfg);
            ok++;
        }
        LOGGER.info("[ShopConfig] loaded shop cfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /** SShopCfg → ShopCfg（字段名即契约，不再依赖 struct 字节 offset） */
    private static ShopCfg toShopConfig(SShopCfg src) {
        if (src == null) {
            return null;
        }

        ShopCfg cfg = new ShopCfg();
        cfg.eOT = src.eOT;
        if (src.goodCPInfo == null) {
            return cfg;
        }
        for (int i = 0; i < src.goodCPInfo.length && i < ShopCfgConsts.MAX_GOODS_CHILD_NUM; i++) {
            GoodCPInfo info = src.goodCPInfo[i];
            if (info == null) {
                continue;
            }
            cfg.goodsId[i] = info.goodsID;
            cfg.cpType[i] = info.cpType;
            cfg.cpCost[i] = info.cpCost;
        }
        return cfg;
    }

    public ShopCfg getShop(int shopId) {
        return shopMap.get(shopId);
    }

    public int size() {
        return shopMap.size();
    }
}

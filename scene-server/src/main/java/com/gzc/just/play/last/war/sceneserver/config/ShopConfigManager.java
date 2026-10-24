package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商店配置（移植 C++ SSCfgMgr::AddShopCfg → m_cShopMap）。
 *
 * 每条 cfg 是 SShopCfg 的内存布局：eOT(4) + SGoodCPInfo[512]，
 * 每项 SGoodCPInfo = uint32 goodsID + uint8 cpType(+3 padding) + int32 cpCost，共 12 字节。
 */
@Component
public class ShopConfigManager {

    private static final Logger logger = LoggerFactory.getLogger(ShopConfigManager.class);

    private static final int GOOD_CP_INFO_SIZE = 12;
    private static final int MAX_GOODS_CHILD_NUM = 512;

    private final Map<Integer, ShopCfg> shopMap = new LinkedHashMap<>();

    public static class ShopCfg {
        public int eOT;
        public final int[] goodsId = new int[MAX_GOODS_CHILD_NUM];
        public final int[] cpType = new int[MAX_GOODS_CHILD_NUM];
        public final int[] cpCost = new int[MAX_GOODS_CHILD_NUM];
    }

    public void loadShopCfgList(CSToSS.NotifyShopCfgList msg) {
        if (msg == null) {
            return;
        }
        int loaded = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            ShopCfg cfg = parseShopCfg(msg.getCfgBytes(i));
            if (cfg == null) {
                continue;
            }
            shopMap.put(cfg.eOT, cfg);
            loaded++;
        }
        logger.info("[ShopConfig] loaded shop cfg: {}", loaded);
    }

    private ShopCfg parseShopCfg(com.google.protobuf.ByteString raw) {
        if (raw == null || raw.size() < 4) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        ShopCfg cfg = new ShopCfg();
        cfg.eOT = buf.getInt(0);
        int available = Math.min(MAX_GOODS_CHILD_NUM, (raw.size() - 4) / GOOD_CP_INFO_SIZE);
        for (int i = 0; i < available; i++) {
            int base = 4 + i * GOOD_CP_INFO_SIZE;
            cfg.goodsId[i] = buf.getInt(base);
            cfg.cpType[i] = buf.get(base + 4) & 0xFF;
            cfg.cpCost[i] = buf.getInt(base + 8);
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

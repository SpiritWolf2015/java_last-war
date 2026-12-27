package com.gzc.just.play.last.war.centralserver.config.cs;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;

import com.gzc.just.play.last.war.common.config.cs.CfgXml;
import com.gzc.just.play.last.war.common.config.cs.ConsumeStruct;
import com.gzc.just.play.last.war.common.config.cs.SHeroBuyCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroChooseCfg;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * CentralServer 侧用户/商城配置（移植 C++ CSUserCfgMgr 中与英雄相关的部分）。
 *
 * 包含 HeroBuyCfg（商品与解锁、免费判定）与 HeroChooseCfg（大厅展示文案），
 * 均只服务 CS 本地，不下发 SceneServer。
 */
@Singleton
public class CsUserCfgManager implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public CsUserCfgManager() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(CsUserCfgManager.class);

    private final Map<Integer, SHeroBuyCfg> heroBuyCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SHeroBuyCfg> heroClientMatchMap = new LinkedHashMap<>();

    private final Map<Integer, SHeroChooseCfg> heroChooseCfgMap = new LinkedHashMap<>();

    private final List<String> invalidWords = new ArrayList<>();

    /** 由启动壳显式调用。 */
    public void init() {
        loadHeroBuyCfg();
        loadHeroChooseCfg();
        loadInvalidWordCfg();
        LOGGER.info("[CsUserCfgManager] loaded heroBuy={} heroChoose={} invalidWords={}",
            heroBuyCfgMap.size(), heroChooseCfgMap.size(), invalidWords.size());
    }

    public Map<Integer, SHeroBuyCfg> getHeroBuyCfgMap() {
        return heroBuyCfgMap;
    }

    /** C++ m_HeroClientMatchMap：英雄 id → 商品配置（仅 commodityID < 101000 的条目） */
    public Map<Integer, SHeroBuyCfg> getHeroClientMatchMap() {
        return heroClientMatchMap;
    }

    public Map<Integer, SHeroChooseCfg> getHeroChooseCfgMap() {
        return heroChooseCfgMap;
    }

    /** 免费英雄 id（C++ GetHeroVec 的第二部分来源） */
    public java.util.List<Integer> freeHeroIds() {
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        for (SHeroBuyCfg cfg : heroBuyCfgMap.values()) {
            if (cfg.heroID > 0 && cfg.hasFreeConsume()) {
                ids.add(cfg.heroID);
            }
        }
        return ids;
    }

    private void loadHeroBuyCfg() {
        Element root = CfgXml.loadRoot(CsConfigConsts.HERO_BUY_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int commodityId = CfgXml.attrIntOf(info, "un32ID", 0);
            if (commodityId == 0) {
                continue;
            }
            SHeroBuyCfg cfg = new SHeroBuyCfg();
            cfg.commodityID = commodityId;
            cfg.heroID = CfgXml.intOf(info, "UnlockHeroID", 0);
            int[] kinds = CfgXml.intListOf(info, "HeroKind", cfg.heroKind.length);
            System.arraycopy(kinds, 0, cfg.heroKind, 0, cfg.heroKind.length);
            cfg.showHot = CfgXml.intOf(info, "bIsShowHot", 0) != 0;
            cfg.defaultSkin = CfgXml.intOf(info, "DefaultSkin", 0);
            cfg.onSaleSkins = CfgXml.intOf(info, "OnSaleSkins", 0);
            cfg.useTimeSpan = CfgXml.longOf(info, "Time", 0);
            cfg.showInShop = CfgXml.boolOf(info, "bIsShowInShop", false);

            // un8ConsumeType 与 n32Price 两个列表按位配对；长度不等则终止（C++ 为 break）
            String typesText = CfgXml.textOf(info, "un8ConsumeType", "");
            String pricesText = CfgXml.textOf(info, "n32Price", "");
            int[] types = CfgXml.parseIntList(typesText, CfgXml.listSize(typesText));
            int[] prices = CfgXml.parseIntList(pricesText, CfgXml.listSize(pricesText));
            int pairs = Math.min(CfgXml.listSize(typesText), CfgXml.listSize(pricesText));
            for (int i = 0; i < pairs && i < types.length && i < prices.length; i++) {
                cfg.consumeList.add(new ConsumeStruct(types[i], prices[i]));
            }

            heroBuyCfgMap.put(commodityId, cfg);
            if (cfg.commodityID < CsConfigConsts.MAX_HERO_CLIENT_MATCH && cfg.heroID > 0) {
                heroClientMatchMap.put(cfg.heroID, cfg);
            }
        }
        if (heroBuyCfgMap.isEmpty()) {
            throw new IllegalStateException("HeroBuyCfg loaded but empty: " + CsConfigConsts.HERO_BUY_CFG_PATH);
        }
    }

    private void loadHeroChooseCfg() {
        Element root = CfgXml.loadRoot(CsConfigConsts.HERO_CHOOSE_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int number = CfgXml.attrIntOf(info, "number", 0);
            if (number == 0) {
                continue;
            }
            SHeroChooseCfg cfg = new SHeroChooseCfg();
            cfg.number = number;
            cfg.nameId = CfgXml.textOf(info, "name_ID", "");
            cfg.nameCh = CfgXml.textOf(info, "name_ch", "");
            cfg.picThumb = CfgXml.intOf(info, "pic_thumb", 0);
            cfg.heroDes = CfgXml.textOf(info, "hero_des", "");
            cfg.heroDes2 = CfgXml.textOf(info, "hero_des2", "");
            cfg.heroDesPassitive = CfgXml.textOf(info, "hero_desPassitive", "");
            cfg.buyDes = CfgXml.textOf(info, "buy_des", "");
            cfg.bacDes = CfgXml.textOf(info, "bac_des", "");
            heroChooseCfgMap.put(number, cfg);
        }
        if (heroChooseCfgMap.isEmpty()) {
            throw new IllegalStateException("HeroChooseCfg loaded but empty: " + CsConfigConsts.HERO_CHOOSE_CFG_PATH);
        }
    }

    /** 加载非法字符表（移植 CCSCfgMgr::LoadInvalidWordCfg，CSUserCfgMgr.cpp:781-806）。 */
    public void loadInvalidWordCfg() {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
            .getResourceAsStream(CsConfigConsts.INVALID_WORD_CFG_PATH)) {
            if (in == null) {
                throw new IllegalStateException(
                    "Invalid word cfg not found on classpath: " + CsConfigConsts.INVALID_WORD_CFG_PATH);
            }
            String contents = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            invalidWords.clear();
            for (String word : contents.split("\\s+")) {
                if (!word.isEmpty()) {
                    invalidWords.add(word);
                }
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load invalid word cfg", e);
        }
    }

    /**
     * 判断昵称是否含非法字符（移植 CCSCfgMgr::CheckInvalidWorld，CSUserCfgMgr.cpp:807-822）。
     *
     * @param word 待校验昵称
     * @return 命中任一非法子串时返回 true
     */
    public boolean checkInvalidWorld(String word) {
        for (String invalid : invalidWords) {
            if (word.contains(invalid)) {
                return true;
            }
        }
        return false;
    }
}

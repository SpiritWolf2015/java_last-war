package com.gzc.just.play.last.war.centralserver.config.cs;

import com.gzc.just.play.last.war.common.config.cs.SGoodsCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.common.config.cs.SShopCfg;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * struct 编解码回归测试：编码后的字节必须能被同一 Codec 完整还原，
 * 且长度等于 C++ sizeof（padding 显式补 0）。
 */
@DisplayName("CsCfgCodecs：struct 小端编解码")
class CsCfgCodecsTest {

    @Test
    @DisplayName("SHeroCfg 编解码往返一致，长度 392")
    void heroRoundTrip() {
        SHeroCfg cfg = new SHeroCfg();
        cfg.eOT = 19999;
        cfg.magicCate = 2;
        cfg.attackWay = 1;
        cfg.baseExp = 10;
        cfg.expGrowth = 10;
        cfg.baseFP.maxHP = 1080;
        cfg.baseFP.phyAttPower = 220;
        cfg.baseFP.moveSpeed = 720;
        cfg.growthFP.maxHP = 90;
        cfg.cpRecover = 5000;
        cfg.collideRadius = 400;
        cfg.skillList[0] = 301;
        cfg.skillList[6] = 307;
        cfg.passitiveSkillList[0] = 9001;
        cfg.emitPos[0] = 1.5f;
        cfg.onHitPos[2] = 2.5f;
        cfg.buyItemList[0] = 110001;
        cfg.buyItemList[31] = 110032;

        byte[] data = CsCfgCodecs.encodeHero(cfg);

        assertEquals(CsCfgCodecs.HERO_CFG_SIZE, data.length);
        SHeroCfg back = CsCfgCodecs.decodeHero(data);
        assertNotNull(back);
        assertEquals(19999, back.eOT);
        assertEquals(1080, back.baseFP.maxHP);
        assertEquals(220, back.baseFP.phyAttPower);
        assertEquals(90, back.growthFP.maxHP);
        assertEquals(5000, back.cpRecover);
        assertEquals(400, back.collideRadius);
        assertEquals(301, back.skillList[0]);
        assertEquals(307, back.skillList[6]);
        assertEquals(9001, back.passitiveSkillList[0]);
        assertEquals(1.5f, back.emitPos[0]);
        assertEquals(2.5f, back.onHitPos[2]);
        assertEquals(110001, back.buyItemList[0]);
        assertEquals(110032, back.buyItemList[31]);
        // eOT 之后的 4 字节 padding 必须写 0（C++ 侧未 memset，Java 侧统一清零）
        assertEquals(0, data[4]);
        assertEquals(0, data[5]);
    }

    @Test
    @DisplayName("SNPCCfg 编解码往返一致，长度 464")
    void npcRoundTrip() {
        SNPCCfg cfg = new SNPCCfg();
        cfg.eOT = 1001;
        cfg.npcCate = 1;
        cfg.npcCateChild = 2;
        cfg.baseFP.attackDist = 300;
        cfg.consumeCP = 12000;
        cfg.collideRadius = 350;
        cfg.skillList[0] = 401;
        cfg.skillList[1] = 402;
        cfg.passiveSkillID[0] = 5001;
        cfg.consumePer[3] = 700;
        cfg.absorbAttriChange[3] = 800;
        cfg.isLocked = true;

        byte[] data = CsCfgCodecs.encodeNpc(cfg);
        assertEquals(CsCfgCodecs.NPC_CFG_SIZE, data.length);

        SNPCCfg back = CsCfgCodecs.decodeNpc(data);
        assertNotNull(back);
        assertEquals(1001, back.eOT);
        assertEquals(1, back.npcCate);
        assertEquals(300, back.baseFP.attackDist);
        assertEquals(12000, back.consumeCP);
        assertEquals(350, back.collideRadius);
        assertEquals(402, back.skillList[1]);
        assertEquals(5001, back.passiveSkillID[0]);
        assertEquals(700, back.consumePer[3]);
        assertEquals(800, back.absorbAttriChange[3]);
        assertEquals(true, back.isLocked);
    }

    @Test
    @DisplayName("SGoodsCfg 编解码往返一致，长度 336")
    void goodsRoundTrip() {
        SGoodsCfg cfg = new SGoodsCfg();
        cfg.goodsID = 110001;
        cfg.eOT = 110001;
        cfg.typeID = 3;
        cfg.effectList[0].attr = 11;
        cfg.effectList[0].val = 22;
        cfg.effectList[0].percent = 33;
        cfg.useTimes = 5;
        cfg.usedDestory = true;
        cfg.skillID = 6001;
        cfg.passiveSkillID[0] = 7001;
        cfg.compose.child1Type = 110002;
        cfg.compose.child2Type = 110003;

        byte[] data = CsCfgCodecs.encodeGoods(cfg);
        assertEquals(CsCfgCodecs.GOODS_CFG_SIZE, data.length);

        SGoodsCfg back = CsCfgCodecs.decodeGoods(data);
        assertNotNull(back);
        assertEquals(110001, back.goodsID);
        assertEquals(3, back.typeID);
        assertEquals(11, back.effectList[0].attr);
        assertEquals(33, back.effectList[0].percent);
        assertEquals(true, back.usedDestory);
        assertEquals(6001, back.skillID);
        assertEquals(7001, back.passiveSkillID[0]);
        assertEquals(110002, back.compose.child1Type);
        assertEquals(110003, back.compose.child2Type);
    }

    @Test
    @DisplayName("SShopCfg / RobotAI / RobotPath 编解码往返一致")
    void shopAndRobotRoundTrip() {
        SShopCfg shop = new SShopCfg();
        shop.eOT = 90001;
        shop.goodCPInfo[0].goodsID = 110001;
        shop.goodCPInfo[0].cpType = 2;
        shop.goodCPInfo[0].cpCost = 500;
        byte[] shopData = CsCfgCodecs.encodeShop(shop);
        assertEquals(CsCfgCodecs.SHOP_CFG_SIZE, shopData.length);
        SShopCfg shopBack = CsCfgCodecs.decodeShop(shopData);
        assertNotNull(shopBack);
        assertEquals(90001, shopBack.eOT);
        assertEquals(110001, shopBack.goodCPInfo[0].goodsID);
        assertEquals(500, shopBack.goodCPInfo[0].cpCost);

        SRobotAICfg ai = new SRobotAICfg();
        ai.aiType = 2;
        ai.id = 1002;
        ai.modelID = 80001;
        ai.nodeType = 2;
        ai.parentID = 1001;
        ai.parameters[0] = 7;
        byte[] aiData = CsCfgCodecs.encodeRobotAI(ai);
        assertEquals(CsCfgCodecs.ROBOT_AI_CFG_SIZE, aiData.length);
        SRobotAICfg aiBack = CsCfgCodecs.decodeRobotAI(aiData);
        assertNotNull(aiBack);
        assertEquals(2, aiBack.aiType);
        assertEquals(80001, aiBack.modelID);
        assertEquals(7, aiBack.parameters[0]);

        SRobotAIPathCfg path = new SRobotAIPathCfg();
        path.id = 1;
        path.mapID = 1000;
        path.campID = 1;
        path.pathID = 3;
        path.x = 4559f;
        path.y = 6006f;
        path.z = 0f;
        byte[] pathData = CsCfgCodecs.encodeRobotPath(path);
        assertEquals(CsCfgCodecs.ROBOT_PATH_CFG_SIZE, pathData.length);
        SRobotAIPathCfg pathBack = CsCfgCodecs.decodeRobotPath(pathData);
        assertNotNull(pathBack);
        assertEquals(1000, pathBack.mapID);
        assertEquals(4559f, pathBack.x);
        assertEquals(6006f, pathBack.y);
    }

    @Test
    @DisplayName("长度不足时 SHALL 返回 null，不抛异常")
    void shortInputReturnsNull() {
        assertNull(CsCfgCodecs.decodeHero(new byte[10]));
        assertNull(CsCfgCodecs.decodeNpc(new byte[10]));
        assertNull(CsCfgCodecs.decodeGoods(new byte[10]));
        assertNull(CsCfgCodecs.decodeShop(new byte[10]));
        assertNull(CsCfgCodecs.decodeRobotAI(new byte[10]));
        assertNull(CsCfgCodecs.decodeRobotPath(new byte[10]));
    }

    @Test
    @DisplayName("真实配置加载后编码再解码 SHALL 与原配置一致")
    void realConfigRoundTrip() {
        CsCfgManager manager = new CsCfgManager();
        manager.init();

        SHeroCfg hero = manager.getHeroCfgMap().get(19999);
        assertNotNull(hero);
        SHeroCfg back = CsCfgCodecs.decodeHero(CsCfgCodecs.encodeHero(hero));
        assertNotNull(back);
        assertEquals(hero.eOT, back.eOT);
        assertEquals(hero.baseFP.maxHP, back.baseFP.maxHP);
        assertEquals(hero.collideRadius, back.collideRadius);
        assertArrayEquals(hero.skillList, back.skillList);
        assertArrayEquals(hero.buyItemList, back.buyItemList);
    }
}

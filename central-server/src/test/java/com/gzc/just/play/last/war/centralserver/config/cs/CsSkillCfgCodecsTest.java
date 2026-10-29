package com.gzc.just.play.last.war.centralserver.config.cs;

import com.gzc.just.play.last.war.common.config.cs.SEffectInfo;
import com.gzc.just.play.last.war.common.config.cs.SPassiveEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBaseCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBufCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLinkCfg;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 技能类 struct 编解码回归测试：编码后的字节必须能被同一 Codec 完整还原，
 * 长度等于约定的 sizeof（基类前缀 1188，与 SceneServer 现有解析一致）。
 */
@DisplayName("CsSkillCfgCodecs：技能 struct 小端编解码")
class CsSkillCfgCodecsTest {

    private static SSkillModelBaseCfg newBase(int modelId, int type) {
        SSkillModelBaseCfg cfg = new SSkillModelAccountCfg();
        cfg.skillModelID = modelId;
        cfg.skillModelType = type;
        cfg.isCoolDown = true;
        cfg.triggerRate = 500;
        cfg.ifAffectBuilding = false;
        cfg.ifAffectHero = true;
        cfg.ifAffectMonster = true;
        cfg.targetType = 1;
        cfg.buffTarget = 2;
        cfg.releaseTimeDelay = 120;
        cfg.skillModelList[0].skillEffectID = 99001;
        cfg.skillModelList[0].delay = 250;
        cfg.skillModelList[0].dependedArr[0] = 88001;
        return cfg;
    }

    @Test
    @DisplayName("NewSkill 编解码往返一致，长度 1240")
    void newSkillRoundTrip() {
        SSNewSkillCfg c = new SSNewSkillCfg();
        c.skillID = 92001;
        c.skillType = 3;
        c.ifNomalAttack = true;
        c.releaseWay = 2;
        c.upgradeLevel = 5;
        c.useMP = 11;
        c.useCP = 33000;
        c.coolDown = 3000;
        c.releaseMilsec = 500;
        c.skillLastTime = 900;
        c.releaseDist = 6.5f;
        c.skillTargetCate = 4;
        c.ifImpact = true;
        c.skillModelList[0].skillEffectID = 20025;
        c.skillModelList[0].delay = 1000;

        byte[] data = CsSkillCfgCodecs.encodeNewSkill(c);
        assertEquals(CsSkillCfgCodecs.NEW_SKILL_CFG_SIZE, data.length);
        SSNewSkillCfg back = CsSkillCfgCodecs.decodeNewSkill(data);
        assertNotNull(back);
        assertEquals(92001, back.skillID);
        assertEquals(true, back.ifNomalAttack);
        assertEquals(5, back.upgradeLevel);
        assertEquals(3000, back.coolDown);
        assertEquals(500, back.releaseMilsec);
        assertEquals(900, back.skillLastTime);
        assertEquals(6.5f, back.releaseDist);
        assertEquals(4, back.skillTargetCate);
        assertEquals(true, back.ifImpact);
        assertEquals(20025, back.skillModelList[0].skillEffectID);
        assertEquals(1000, back.skillModelList[0].delay);
    }

    @Test
    @DisplayName("Account 编解码往返一致（含 SEffectInfo）")
    void accountRoundTrip() {
        SSkillModelAccountCfg c = new SSkillModelAccountCfg();
        SSkillModelBaseCfg base = newBase(60001, CsSkillCfgManager.TYPE_CACULATE);
        copyBase(base, c);
        c.effectInfo.effectCate = 1;
        c.effectInfo.effectBaseValue = 100;
        c.effectInfo.addCacuCate[0] = 1;
        c.effectInfo.addCacuValue[0] = 1000;
        c.effectInfo.multCacuCate[0] = 31;
        c.effectInfo.multCacuValue[0] = 10;
        c.effectInfo.ifBlastAttack = true;
        c.effectInfo.blastAttPercent = 300;
        c.effectInfo.blastAttRate = 500;

        byte[] data = CsSkillCfgCodecs.encodeAccount(c);
        assertEquals(CsSkillCfgCodecs.ACCOUNT_CFG_SIZE, data.length);
        SSkillModelAccountCfg back = CsSkillCfgCodecs.decodeAccount(data);
        assertNotNull(back);
        assertEquals(60001, back.skillModelID);
        assertEquals(500, back.triggerRate);
        assertEquals(1, back.targetType);
        assertEquals(99001, back.skillModelList[0].skillEffectID);
        assertEquals(1, back.effectInfo.effectCate);
        assertEquals(1000, back.effectInfo.addCacuValue[0]);
        assertEquals(31, back.effectInfo.multCacuCate[0]);
        assertEquals(true, back.effectInfo.ifBlastAttack);
        assertEquals(500, back.effectInfo.blastAttRate);
    }

    @Test
    @DisplayName("Buf / Link 多组效果链编解码往返一致")
    void bufAndLinkRoundTrip() {
        SSkillModelBufCfg buf = new SSkillModelBufCfg();
        copyBase(newBase(70001, CsSkillCfgManager.TYPE_BUF), buf);
        buf.buffType = 2;
        buf.startModelList[0].skillEffectID = 111;
        buf.intervalModelList[0].skillEffectID = 222;
        buf.endModelList[0].skillEffectID = 333;
        byte[] bufData = CsSkillCfgCodecs.encodeBuf(buf);
        assertEquals(CsSkillCfgCodecs.BUF_CFG_SIZE, bufData.length);
        SSkillModelBufCfg bufBack = CsSkillCfgCodecs.decodeBuf(bufData);
        assertNotNull(bufBack);
        assertEquals(2, bufBack.buffType);
        assertEquals(111, bufBack.startModelList[0].skillEffectID);
        assertEquals(222, bufBack.intervalModelList[0].skillEffectID);
        assertEquals(333, bufBack.endModelList[0].skillEffectID);

        SSkillModelLinkCfg link = new SSkillModelLinkCfg();
        copyBase(newBase(70002, CsSkillCfgManager.TYPE_LINK), link);
        link.farthestDistance = 800;
        link.breakModelList[0].skillEffectID = 444;
        link.finishModelList[0].skillEffectID = 555;
        byte[] linkData = CsSkillCfgCodecs.encodeLink(link);
        assertEquals(CsSkillCfgCodecs.LINK_CFG_SIZE, linkData.length);
        SSkillModelLinkCfg linkBack = CsSkillCfgCodecs.decodeLink(linkData);
        assertNotNull(linkBack);
        assertEquals(800, linkBack.farthestDistance);
        assertEquals(444, linkBack.breakModelList[0].skillEffectID);
        assertEquals(555, linkBack.finishModelList[0].skillEffectID);
    }


    @Test
    @DisplayName("Buf 字节布局对齐 C++ SSkillModelBufCfg（sizeof=4968，四段效果链偏移）")
    void bufLayoutMatchesCppStruct() {
        SSkillModelBufCfg buf = new SSkillModelBufCfg();
        copyBase(newBase(70003, CsSkillCfgManager.TYPE_BUF), buf);
        buf.buffType = 2;
        buf.effectLastTick = 3000;
        buf.ifClearAtDie = true;
        buf.flyEffectID = 1;
        buf.startModelList[0].skillEffectID = 111;
        buf.intervalModelList[0].skillEffectID = 222;
        buf.endModelList[0].skillEffectID = 333;
        buf.effectInfo.effectCate = 2;

        byte[] data = CsSkillCfgCodecs.encodeBuf(buf);

        // C++ SSkillModelBufCfg（FBAll_Const.h:2428）：
        // 1188 useMp / 1192 useHp / 1196 useCP / 1200 eBuffType / 1204 lastTick / 1208 interval
        // 1212 eReplaceType / 1216 replaceTimes / 1220 rejectId / 1224 replaceId
        // 1228 bIfClearAtDie(1B) / 1229 n32FlyEffectID(BOOLEAN，不是 INT32)
        // 1232 asSkillStartModelList[16] / 2384 asSkillIntervalModelList[16]
        // 3536 asSkillEndModelList[16] / 4688 sEffectInfo(280) -> sizeof = 4968
        assertEquals(4968, data.length);
        assertEquals(2, readIntLE(data, 1200));
        assertEquals(3000, readIntLE(data, 1204));
        assertEquals(1, data[1228]);
        assertEquals(1, data[1229]);
        assertEquals(111, readIntLE(data, 1232));
        assertEquals(222, readIntLE(data, 2384));
        assertEquals(333, readIntLE(data, 3536));
        assertEquals(2, readIntLE(data, 4688));
    }

    private static int readIntLE(byte[] data, int offset) {
        return java.nio.ByteBuffer.wrap(data)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .getInt(offset);
    }

    @Test
    @DisplayName("被动技能与三种效果编解码往返一致")
    void passiveRoundTrip() {
        SPassiveSkillCfg p = new SPassiveSkillCfg();
        p.passiveSkillID = 80001;
        p.upgradeLevel = 3;
        p.cooldown = 1500;
        p.triggerType[0] = 7;
        p.triggerRate = 600;
        p.ifAffectHero = true;
        p.passiveSkillTargetType = 2;
        p.skillModelList[0].skillEffectID = 99001;
        p.passitiveEffectList[0] = 1234;
        p.ifSendColdDown = true;
        byte[] data = CsSkillCfgCodecs.encodePassiveSkill(p);
        assertEquals(CsSkillCfgCodecs.PASSIVE_SKILL_CFG_SIZE, data.length);
        SPassiveSkillCfg back = CsSkillCfgCodecs.decodePassiveSkill(data);
        assertNotNull(back);
        assertEquals(80001, back.passiveSkillID);
        assertEquals(3, back.upgradeLevel);
        assertEquals(1500, back.cooldown);
        assertEquals(7, back.triggerType[0]);
        assertEquals(2, back.passiveSkillTargetType);
        assertEquals(99001, back.skillModelList[0].skillEffectID);
        assertEquals(1234, back.passitiveEffectList[0]);
        assertEquals(true, back.ifSendColdDown);

        SPassiveEffectCfg e = new SPassiveEffectCfg();
        e.passitiveEffectID = 90001;
        e.baseValue = 50;
        e.percent = 300;
        e.targetHealthPercent = 40;
        e.selfHealthPercent = 60;
        SPassiveEffectCfg eBack = CsSkillCfgCodecs.decodePassiveEffect(CsSkillCfgCodecs.encodePassiveEffect(e));
        assertNotNull(eBack);
        assertEquals(90001, eBack.passitiveEffectID);
        assertArrayEquals(new int[]{50, 300, 40, 60},
                new int[]{eBack.baseValue, eBack.percent, eBack.targetHealthPercent, eBack.selfHealthPercent});

        SPassiveEffectCfg r = new SPassiveEffectCfg();
        r.passitiveEffectID = 90002;
        r.waitMilSec = 5000;
        r.baseHP = 100;
        r.percentHP = 20;
        r.baseMP = 50;
        r.percentMP = 10;
        SPassiveEffectCfg rBack = CsSkillCfgCodecs.decodePassiveRelive(CsSkillCfgCodecs.encodePassiveRelive(r));
        assertNotNull(rBack);
        assertEquals(5000, rBack.waitMilSec);
        assertEquals(20, rBack.percentHP);
    }

    @Test
    @DisplayName("长度不足时 SHALL 返回 null")
    void shortInputReturnsNull() {
        assertNull(CsSkillCfgCodecs.decodeNewSkill(new byte[10]));
        assertNull(CsSkillCfgCodecs.decodeAccount(new byte[10]));
        assertNull(CsSkillCfgCodecs.decodePassiveSkill(new byte[10]));
    }

    private static void copyBase(SSkillModelBaseCfg from, SSkillModelBaseCfg to) {
        to.skillModelID = from.skillModelID;
        to.skillModelType = from.skillModelType;
        to.isCoolDown = from.isCoolDown;
        to.triggerRate = from.triggerRate;
        to.ifAffectBuilding = from.ifAffectBuilding;
        to.ifAffectHero = from.ifAffectHero;
        to.ifAffectMonster = from.ifAffectMonster;
        to.targetType = from.targetType;
        to.buffTarget = from.buffTarget;
        to.releaseTimeDelay = from.releaseTimeDelay;
        System.arraycopy(from.skillModelList, 0, to.skillModelList, 0, from.skillModelList.length);
        for (int i = 0; i < from.skillModelList.length; i++) {
            to.skillModelList[i].skillEffectID = from.skillModelList[i].skillEffectID;
            to.skillModelList[i].delay = from.skillModelList[i].delay;
            System.arraycopy(from.skillModelList[i].dependedArr, 0, to.skillModelList[i].dependedArr, 0,
                    from.skillModelList[i].dependedArr.length);
        }
    }
}

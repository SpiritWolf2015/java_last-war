package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 单个 AI 座位的选英雄计时状态（对齐 C++ m_asBattleUserInfo 的
 * tAiNextSelectHeroTime / un8AIChooseTimes，SSBattle.cpp:206-285）。
 */
@Getter
@Setter
public class AiHeroSelectState implements InBattlePojo {

    /** 下一次触发选英雄的时间戳（毫秒）。 */
    private long nextSelectTimeMillis;

    /** 已试选次数。 */
    private int chooseTimes;
}

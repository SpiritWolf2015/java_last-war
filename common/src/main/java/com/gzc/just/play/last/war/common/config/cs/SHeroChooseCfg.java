package com.gzc.just.play.last.war.common.config.cs;

/**
 * 英雄展示配置（移植 C++ LoadHeroChooseCfg 读取的 HeroChooseCfg.xml）。
 *
 * 仅 CentralServer 本地使用（大厅英雄展示文案），不下发 SceneServer；
 * XML 里的富文本描述原样保留。
 */
public class SHeroChooseCfg {

    /** XML 属性 number，对应英雄 id */
    public int number;

    /** XML 键 name_ID */
    public String nameId = "";

    /** XML 键 name_ch */
    public String nameCh = "";

    /** XML 键 pic_thumb */
    public int picThumb;

    /** XML 键 hero_des */
    public String heroDes = "";

    /** XML 键 hero_des2 */
    public String heroDes2 = "";

    /** XML 键 hero_desPassitive */
    public String heroDesPassitive = "";

    /** XML 键 buy_des */
    public String buyDes = "";

    /** XML 键 bac_des */
    public String bacDes = "";
}

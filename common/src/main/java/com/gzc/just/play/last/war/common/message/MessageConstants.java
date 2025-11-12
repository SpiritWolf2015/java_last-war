package com.gzc.just.play.last.war.common.message;

/**
 * 消息常量定义
 * 对应Unity客户端NetworkManager.cs中定义的消息类型
 */
public class MessageConstants {
    
    // ==================== 客户端到网关服务器 (CGToGS) ====================
    
    // 用户相关
    public static final int CG_USER_LOGIN = 1001;           // 用户登录
    public static final int CG_USER_LOGOUT = 1002;          // 用户登出
    public static final int CG_USER_RECONNECT = 1003;       // 用户重连
    
    // 战斗相关
    public static final int CG_ENTER_BATTLE = 2001;         // 进入战斗
    public static final int CG_LEAVE_BATTLE = 2002;         // 离开战斗
    public static final int CG_SELECT_HERO = 2003;          // 选择英雄
    public static final int CG_SELECT_RUNE = 2004;           // 选择符文
    public static final int CG_HERO_READY = 2005;           // 英雄准备
    public static final int CG_LOAD_COMPLETE = 2006;         // 加载完成
    
    // 游戏操作
    public static final int CG_MOVE_HERO = 3001;            // 移动英雄
    public static final int CG_USE_SKILL = 3002;            // 使用技能
    public static final int CG_ATTACK_TARGET = 3003;        // 攻击目标
    public static final int CG_PURCHASE_ITEM = 3004;        // 购买物品
    public static final int CG_USE_ITEM = 3005;             // 使用物品
    
    // 心跳
    public static final int CG_HEARTBEAT = 9001;            // 心跳
    
    // ==================== 网关服务器到客户端 (GSToGC) ====================
    
    // 用户响应
    public static final int GS_USER_LOGIN_RESP = 1101;      // 登录响应
    public static final int GS_USER_LOGOUT_RESP = 1102;     // 登出响应
    public static final int GS_USER_RECONNECT_RESP = 1103;  // 重连响应
    
    // 战斗状态
    public static final int GS_BATTLE_STATE_CHANGE = 2101;  // 战斗状态变化
    public static final int GS_ENTER_BATTLE_RESP = 2102;    // 进入战斗响应
    public static final int GS_LEAVE_BATTLE_RESP = 2103;    // 离开战斗响应
    public static final int GS_SELECT_HERO_RESP = 2104;     // 选择英雄响应
    public static final int GS_SELECT_RUNE_RESP = 2105;    // 选择符文响应
    
    // 游戏对象
    public static final int GS_GO_APPEAR = 3101;           // 游戏对象出现
    public static final int GS_GO_DISAPPEAR = 3102;         // 游戏对象消失
    public static final int GS_HP_CHANGE = 3103;            // HP变化
    public static final int GS_MP_CHANGE = 3104;            // MP变化
    public static final int GS_POS_CHANGE = 3105;           // 位置变化
    public static final int GS_ROTATION_CHANGE = 3106;      // 旋转变化
    public static final int GS_STATE_CHANGE = 3107;          // 状态变化
    
    // 技能相关
    public static final int GS_SKILL_EMIT = 3201;           // 技能发射
    public static final int GS_SKILL_HIT = 3202;             // 技能命中
    public static final int GS_BUFF_EFFECT = 3203;          // Buff效果
    public static final int GS_SKILL_MODEL_START = 3204;     // 技能模型开始
    public static final int GS_SKILL_MODEL_STOP = 3205;      // 技能模型停止
    
    // 战斗信息
    public static final int GS_BATTLE_HERO_INFO = 3301;      // 战斗英雄信息
    public static final int GS_BATTLE_RESULT = 3302;        // 战斗结果
    public static final int GS_HERO_KILLS = 3303;           // 英雄击杀
    public static final int GS_BATTLE_DESTROY = 3304;        // 战斗摧毁
    public static final int GS_BATTLE_FREE_STATE = 3305;     // 战斗自由状态
    public static final int GS_BATTLE_CUR_CP = 3306;        // 战斗当前CP
    public static final int GS_BATTLE_CUR_DEAD_TIMES = 3307; // 战斗当前死亡次数
    
    // 建筑相关
    public static final int GS_BUILDING_DESTROY = 3401;     // 建筑摧毁
    public static final int GS_BUILDING_HP_CHANGE = 3402;    // 建筑HP变化
    
    // 特殊效果
    public static final int GS_ABSORB_BEGIN = 3501;         // 吸收开始
    public static final int GS_ABSORB_RES = 3502;           // 吸收结果
    public static final int GS_NOTIFY_BORN_OBJ = 3503;      // 通知出生对象
    public static final int GS_NOTIFY_SUMMON_LIFE = 3504;   // 通知召唤物生命
    public static final int GS_DESTROY_EMIT_EFFECT = 3505;   // 销毁发射效果
    
    // 心跳
    public static final int GS_HEARTBEAT_RESP = 9101;         // 心跳响应
    
    // ==================== 网关服务器到场景服务器 (GSToSS) ====================
    
    // 用户操作转发
    public static final int GS_SS_USER_OPERATION = 5001;     // 用户操作转发
    
    // ==================== 场景服务器到网关服务器 (SSToGS) ====================
    
    // 游戏状态广播
    public static final int SS_GS_BROADCAST = 6001;          // 广播游戏状态
    
    // ==================== 服务器内部消息 ====================
    
    // 注册相关
    public static final int SERVER_REGISTER = 7001;          // 服务器注册
    public static final int SERVER_REGISTER_RESP = 7002;     // 服务器注册响应
    public static final int SERVER_HEARTBEAT = 7003;         // 服务器心跳
    
    // 负载均衡
    public static final int LOAD_BALANCE_REPORT = 8001;      // 负载报告
    public static final int USER_ASSIGN = 8002;             // 用户分配
}
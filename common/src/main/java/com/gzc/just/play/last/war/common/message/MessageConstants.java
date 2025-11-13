package com.gzc.just.play.last.war.common.message;

public class MessageConstants {

    public static final int CG_USER_LOGIN = 1001;           
    public static final int CG_USER_LOGOUT = 1002;          
    public static final int CG_USER_RECONNECT = 1003;       

    public static final int CG_ENTER_BATTLE = 2001;         
    public static final int CG_LEAVE_BATTLE = 2002;         
    public static final int CG_SELECT_HERO = 2003;          
    public static final int CG_SELECT_RUNE = 2004;           
    public static final int CG_HERO_READY = 2005;           
    public static final int CG_LOAD_COMPLETE = 2006;         

    public static final int CG_MOVE_HERO = 3001;            
    public static final int CG_USE_SKILL = 3002;            
    public static final int CG_ATTACK_TARGET = 3003;        
    public static final int CG_PURCHASE_ITEM = 3004;        
    public static final int CG_USE_ITEM = 3005;             

    public static final int CG_HEARTBEAT = 9001;            

    public static final int GS_USER_LOGIN_RESP = 1101;      
    public static final int GS_USER_LOGOUT_RESP = 1102;     
    public static final int GS_USER_RECONNECT_RESP = 1103;  

    public static final int GS_BATTLE_STATE_CHANGE = 2101;  
    public static final int GS_ENTER_BATTLE_RESP = 2102;    
    public static final int GS_LEAVE_BATTLE_RESP = 2103;    
    public static final int GS_SELECT_HERO_RESP = 2104;     
    public static final int GS_SELECT_RUNE_RESP = 2105;     

    public static final int GS_GO_APPEAR = 3101;           
    public static final int GS_GO_DISAPPEAR = 3102;         
    public static final int GS_HP_CHANGE = 3103;            
    public static final int GS_MP_CHANGE = 3104;            
    public static final int GS_POS_CHANGE = 3105;           
    public static final int GS_ROTATION_CHANGE = 3106;      
    public static final int GS_STATE_CHANGE = 3107;         

    public static final int GS_SKILL_EMIT = 3201;           
    public static final int GS_SKILL_HIT = 3202;            
    public static final int GS_BUFF_EFFECT = 3203;          
    public static final int GS_SKILL_MODEL_START = 3204;    
    public static final int GS_SKILL_MODEL_STOP = 3205;     

    public static final int GS_BATTLE_HERO_INFO = 3301;     
    public static final int GS_BATTLE_RESULT = 3302;       
    public static final int GS_HERO_KILLS = 3303;          
    public static final int GS_BATTLE_DESTROY = 3304;       
    public static final int GS_BATTLE_FREE_STATE = 3305;    
    public static final int GS_BATTLE_CUR_CP = 3306;       
    public static final int GS_BATTLE_CUR_DEAD_TIMES = 3307; 

    public static final int GS_BUILDING_DESTROY = 3401;     
    public static final int GS_BUILDING_HP_CHANGE = 3402;    

    public static final int GS_ABSORB_BEGIN = 3501;         
    public static final int GS_ABSORB_RES = 3502;           
    public static final int GS_NOTIFY_BORN_OBJ = 3503;      
    public static final int GS_NOTIFY_SUMMON_LIFE = 3504;   
    public static final int GS_DESTROY_EMIT_EFFECT = 3505;  

    public static final int GS_HEARTBEAT_RESP = 9101;       

    public static final int GS_SS_USER_OPERATION = 5001;    

    public static final int SS_GS_BROADCAST = 6001;         

    public static final int SERVER_REGISTER = 7001;        
    public static final int SERVER_REGISTER_RESP = 7002;   
    public static final int SERVER_HEARTBEAT = 7003;        

    public static final int LOAD_BALANCE_REPORT = 8001;    
    public static final int USER_ASSIGN = 8002;           
}

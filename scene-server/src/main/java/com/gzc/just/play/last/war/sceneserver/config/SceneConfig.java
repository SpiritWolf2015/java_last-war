package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 场景配置类 - 增强版，包含所有被引用的方法和字段
 */
public class SceneConfig {
    private int sceneId;
    private String sceneName;
    private int maxPlayers;
    private int mapWidth;
    private int mapHeight;
    private String terrainType;
    private boolean enablePvp;
    private boolean aiEnabled;
    private int miniBattleObjNum;
    private int aiUpdateInterval;
    private int maxBattleCount;
    
    public SceneConfig() {
    }
    
    public SceneConfig(int sceneId, String sceneName, int maxPlayers) {
        this.sceneId = sceneId;
        this.sceneName = sceneName;
        this.maxPlayers = maxPlayers;
        this.mapWidth = 1000;
        this.mapHeight = 1000;
        this.terrainType = "PLAIN";
        this.enablePvp = true;
        this.aiEnabled = true;
        this.miniBattleObjNum = 10;
        this.aiUpdateInterval = 100;
        this.maxBattleCount = 100;
    }
    
    // Getters and setters - 包含所有被引用的方法
    public int getSceneId() {
        return sceneId;
    }
    
    public void setSceneId(int sceneId) {
        this.sceneId = sceneId;
    }
    
    public String getSceneName() {
        return sceneName;
    }
    
    public void setSceneName(String sceneName) {
        this.sceneName = sceneName;
    }
    
    public int getMaxPlayers() {
        return maxPlayers;
    }
    
    public void setMaxPlayers(int maxPlayers) {
        this.maxPlayers = maxPlayers;
    }
    
    public int getMapWidth() {
        return mapWidth;
    }
    
    public void setMapWidth(int mapWidth) {
        this.mapWidth = mapWidth;
    }
    
    public int getMapHeight() {
        return mapHeight;
    }
    
    public void setMapHeight(int mapHeight) {
        this.mapHeight = mapHeight;
    }
    
    public String getTerrainType() {
        return terrainType;
    }
    
    public void setTerrainType(String terrainType) {
        this.terrainType = terrainType;
    }
    
    public boolean isEnablePvp() {
        return enablePvp;
    }
    
    public void setEnablePvp(boolean enablePvp) {
        this.enablePvp = enablePvp;
    }
    
    public boolean isAiEnabled() {
        return aiEnabled;
    }
    
    public void setAiEnabled(boolean aiEnabled) {
        this.aiEnabled = aiEnabled;
    }
    
    public int getMiniBattleObjNum() {
        return miniBattleObjNum;
    }
    
    public void setMiniBattleObjNum(int miniBattleObjNum) {
        this.miniBattleObjNum = miniBattleObjNum;
    }
    
    public int getAiUpdateInterval() {
        return aiUpdateInterval;
    }
    
    public void setAiUpdateInterval(int aiUpdateInterval) {
        this.aiUpdateInterval = aiUpdateInterval;
    }
    
    public int getMaxBattleCount() {
        return maxBattleCount;
    }
    
    public void setMaxBattleCount(int maxBattleCount) {
        this.maxBattleCount = maxBattleCount;
    }
}
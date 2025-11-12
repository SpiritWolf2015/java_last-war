package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.game.GameUnit;
import com.gzc.just.play.last.war.game.SightLight;
import com.gzc.just.play.last.war.game.SightObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 视野管理器
 * 对应C++中的CSSightMgr
 */
public class SightManager {
    private static final Logger logger = LoggerFactory.getLogger(SightManager.class);
    
    private final Battle battle;
    
    // 视野光源和对象
    private final Map<Long, SightLight> sightLights = new ConcurrentHashMap<>();
    private final Map<Long, SightObject> sightObjects = new ConcurrentHashMap<>();
    
    // 视野网格
    private final int gridWidth;
    private final int gridHeight;
    private final float cellSize;
    private final List<SightObject>[][] sightGrid;
    
    public SightManager(Battle battle) {
        this.battle = battle;
        
        // 初始化视野网格（假设地图大小为10000x10000，每个格子1000）
        this.gridWidth = 10;
        this.gridHeight = 10;
        this.cellSize = 1000.0f;
        this.sightGrid = new List[gridWidth][gridHeight];
        
        // 初始化网格
        for (int x = 0; x < gridWidth; x++) {
            for (int y = 0; y < gridHeight; y++) {
                sightGrid[x][y] = new ArrayList<>();
            }
        }
    }
    
    /**
     * 初始化视野系统
     */
    public void initialize() {
        // 将所有游戏对象添加到视野系统
        for (GameUnit unit : battle.getGameObjectMap().values()) {
            if (unit instanceof SightLight) {
                addSightLight((SightLight) unit);
            }
            if (unit instanceof SightObject) {
                addSightObject((SightObject) unit);
            }
        }
    }
    
    /**
     * 更新视野
     */
    public void update(long currentTime) {
        // 更新视野对象
        sightObjects.values().forEach(obj -> updateSightObject(obj, currentTime));
        
        // 更新视野检测
        updateVisibility();
    }
    
    /**
     * 添加视野光源
     */
    public void addSightLight(SightLight light) {
        sightLights.put((long) light.hashCode(), light);
    }
    
    /**
     * 移除视野光源
     */
    public void removeSightLight(SightLight light) {
        sightLights.remove((long) light.hashCode());
    }
    
    /**
     * 添加视野对象
     */
    public void addSightObject(SightObject obj) {
        sightObjects.put((long) obj.hashCode(), obj);
        
        // 添加到网格
        int gridX = (int) (obj.getSightPosX() / cellSize);
        int gridY = (int) (obj.getSightPosY() / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            sightGrid[gridX][gridY].add(obj);
        }
    }
    
    /**
     * 移除视野对象
     */
    public void removeSightObject(SightObject obj) {
        sightObjects.remove((long) obj.hashCode());
        
        // 从网格中移除
        int gridX = (int) (obj.getSightPosX() / cellSize);
        int gridY = (int) (obj.getSightPosY() / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            sightGrid[gridX][gridY].remove(obj);
        }
    }
    
    /**
     * 更新视野对象
     */
    private void updateSightObject(SightObject obj, long currentTime) {
        // 检查位置是否变化
        int oldGridX = (int) (obj.getSightPosX() / cellSize);
        int oldGridY = (int) (obj.getSightPosY() / cellSize);
        
        int newGridX = oldGridX;
        int newGridY = oldGridY;
        
        // 如果对象是GameUnit，更新位置
        if (obj instanceof GameUnit) {
            GameUnit unit = (GameUnit) obj;
            newGridX = (int) (unit.getPosition().x / cellSize);
            newGridY = (int) (unit.getPosition().z / cellSize);
        }
        
        // 如果位置变化，更新网格
        if (oldGridX != newGridX || oldGridY != newGridY) {
            if (oldGridX >= 0 && oldGridX < gridWidth && oldGridY >= 0 && oldGridY < gridHeight) {
                sightGrid[oldGridX][oldGridY].remove(obj);
            }
            
            if (newGridX >= 0 && newGridX < gridWidth && newGridY >= 0 && newGridY < gridHeight) {
                sightGrid[newGridX][newGridY].add(obj);
            }
        }
    }
    
    /**
     * 更新可见性
     */
    private void updateVisibility() {
        // 对于每个视野光源，检测可见的对象
        sightLights.values().forEach(light -> {
            List<SightObject> visibleObjects = getVisibleObjects(light);
            
            // 发送可见对象到客户端
            sendVisibleObjectsToClient(light, visibleObjects);
        });
    }
    
    /**
     * 获取视野光源可见的对象
     */
    private List<SightObject> getVisibleObjects(SightLight light) {
        List<SightObject> visibleObjects = new ArrayList<>();
        
        float lightX = light.getSightX();
        float lightY = light.getSightY();
        float lightDistance = light.getLightDistance();
        
        // 计算可能相交的网格范围
        int startX = Math.max(0, (int) ((lightX - lightDistance) / cellSize));
        int endX = Math.min(gridWidth - 1, (int) ((lightX + lightDistance) / cellSize));
        int startY = Math.max(0, (int) ((lightY - lightDistance) / cellSize));
        int endY = Math.min(gridHeight - 1, (int) ((lightY + lightDistance) / cellSize));
        
        // 检查网格中的对象
        for (int x = startX; x <= endX; x++) {
            for (int y = startY; y <= endY; y++) {
                for (SightObject obj : sightGrid[x][y]) {
                    // 跳过自己
                    if (obj == light) {
                        continue;
                    }
                    
                    // 跳过隐身对象
                    if (obj.isInvisible()) {
                        continue;
                    }
                    
                    // 计算距离
                    float distance = (float) Math.sqrt(
                        Math.pow(lightX - obj.getSightPosX(), 2) + 
                        Math.pow(lightY - obj.getSightPosY(), 2)
                    );
                    
                    // 如果在视野范围内
                    if (distance <= lightDistance) {
                        visibleObjects.add(obj);
                    }
                }
            }
        }
        
        return visibleObjects;
    }
    
    /**
     * 发送可见对象到客户端
     */
    private void sendVisibleObjectsToClient(SightLight light, List<SightObject> visibleObjects) {
        // 实现发送可见对象到客户端的逻辑
        // 这里可以与网络系统集成
    }
}
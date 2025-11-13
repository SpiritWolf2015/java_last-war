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
 * è§éç®¡çå?
 * å¯¹åºC++ä¸­çCSSightMgr
 */
public class SightManager {
    private static final Logger logger = LoggerFactory.getLogger(SightManager.class);
    
    private final Battle battle;
    
    // è§éåæºåå¯¹è±?
    private final Map<Long, SightLight> sightLights = new ConcurrentHashMap<>();
    private final Map<Long, SightObject> sightObjects = new ConcurrentHashMap<>();
    
    // è§éç½æ ¼
    private final int gridWidth;
    private final int gridHeight;
    private final float cellSize;
    private final List<SightObject>[][] sightGrid;
    
    public SightManager(Battle battle) {
        this.battle = battle;
        
        // åå§åè§éç½æ ¼ï¼åè®¾å°å¾å¤§å°ä¸?0000x10000ï¼æ¯ä¸ªæ ¼å­?000ï¼?
        this.gridWidth = 10;
        this.gridHeight = 10;
        this.cellSize = 1000.0f;
        this.sightGrid = new List[gridWidth][gridHeight];
        
        // åå§åç½æ ?
        for (int x = 0; x < gridWidth; x++) {
            for (int y = 0; y < gridHeight; y++) {
                sightGrid[x][y] = new ArrayList<>();
            }
        }
    }
    
    /**
     * åå§åè§éç³»ç»?
     */
    public void initialize() {
        // å°æææ¸¸æå¯¹è±¡æ·»å å°è§éç³»ç»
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
     * æ´æ°è§é
     */
    public void update(long currentTime) {
        // æ´æ°è§éå¯¹è±¡
        sightObjects.values().forEach(obj -> updateSightObject(obj, currentTime));
        
        // æ´æ°è§éæ£æµ?
        updateVisibility();
    }
    
    /**
     * æ·»å è§éåæº
     */
    public void addSightLight(SightLight light) {
        sightLights.put((long) light.hashCode(), light);
    }
    
    /**
     * ç§»é¤è§éåæº
     */
    public void removeSightLight(SightLight light) {
        sightLights.remove((long) light.hashCode());
    }
    
    /**
     * æ·»å è§éå¯¹è±¡
     */
    public void addSightObject(SightObject obj) {
        sightObjects.put((long) obj.hashCode(), obj);
        
        // æ·»å å°ç½æ ?
        int gridX = (int) (obj.getSightPosX() / cellSize);
        int gridY = (int) (obj.getSightPosY() / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            sightGrid[gridX][gridY].add(obj);
        }
    }
    
    /**
     * ç§»é¤è§éå¯¹è±¡
     */
    public void removeSightObject(SightObject obj) {
        sightObjects.remove((long) obj.hashCode());
        
        // ä»ç½æ ¼ä¸­ç§»é¤
        int gridX = (int) (obj.getSightPosX() / cellSize);
        int gridY = (int) (obj.getSightPosY() / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            sightGrid[gridX][gridY].remove(obj);
        }
    }
    
    /**
     * æ´æ°è§éå¯¹è±¡
     */
    private void updateSightObject(SightObject obj, long currentTime) {
        // æ£æ¥ä½ç½®æ¯å¦åå?
        int oldGridX = (int) (obj.getSightPosX() / cellSize);
        int oldGridY = (int) (obj.getSightPosY() / cellSize);
        
        int newGridX = oldGridX;
        int newGridY = oldGridY;
        
        // å¦æå¯¹è±¡æ¯GameUnitï¼æ´æ°ä½ç½?
        if (obj instanceof GameUnit) {
            GameUnit unit = (GameUnit) obj;
            newGridX = (int) (unit.getPosition().x / cellSize);
            newGridY = (int) (unit.getPosition().z / cellSize);
        }
        
        // å¦æä½ç½®ååï¼æ´æ°ç½æ ?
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
     * æ´æ°å¯è§æ?
     */
    private void updateVisibility() {
        // å¯¹äºæ¯ä¸ªè§éåæºï¼æ£æµå¯è§çå¯¹è±¡
        sightLights.values().forEach(light -> {
            List<SightObject> visibleObjects = getVisibleObjects(light);
            
            // åéå¯è§å¯¹è±¡å°å®¢æ·ç«?
            sendVisibleObjectsToClient(light, visibleObjects);
        });
    }
    
    /**
     * è·åè§éåæºå¯è§çå¯¹è±?
     */
    private List<SightObject> getVisibleObjects(SightLight light) {
        List<SightObject> visibleObjects = new ArrayList<>();
        
        float lightX = light.getSightX();
        float lightY = light.getSightY();
        float lightDistance = light.getLightDistance();
        
        // è®¡ç®å¯è½ç¸äº¤çç½æ ¼èå?
        int startX = Math.max(0, (int) ((lightX - lightDistance) / cellSize));
        int endX = Math.min(gridWidth - 1, (int) ((lightX + lightDistance) / cellSize));
        int startY = Math.max(0, (int) ((lightY - lightDistance) / cellSize));
        int endY = Math.min(gridHeight - 1, (int) ((lightY + lightDistance) / cellSize));
        
        // æ£æ¥ç½æ ¼ä¸­çå¯¹è±?
        for (int x = startX; x <= endX; x++) {
            for (int y = startY; y <= endY; y++) {
                for (SightObject obj : sightGrid[x][y]) {
                    // è·³è¿èªå·±
                    if (obj == light) {
                        continue;
                    }
                    
                    // è·³è¿éèº«å¯¹è±¡
                    if (obj.isInvisible()) {
                        continue;
                    }
                    
                    // è®¡ç®è·ç¦»
                    float distance = (float) Math.sqrt(
                        Math.pow(lightX - obj.getSightPosX(), 2) + 
                        Math.pow(lightY - obj.getSightPosY(), 2)
                    );
                    
                    // å¦æå¨è§éèå´å
                    if (distance <= lightDistance) {
                        visibleObjects.add(obj);
                    }
                }
            }
        }
        
        return visibleObjects;
    }
    
    /**
     * åéå¯è§å¯¹è±¡å°å®¢æ·ç«?
     */
    private void sendVisibleObjectsToClient(SightLight light, List<SightObject> visibleObjects) {
        // å®ç°åéå¯è§å¯¹è±¡å°å®¢æ·ç«¯çé»è¾
        // è¿éå¯ä»¥ä¸ç½ç»ç³»ç»éæ?
    }
}

package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.game.GameUnit;
import com.gzc.just.play.last.war.game.MoveObject;
import com.gzc.just.play.last.war.game.MoveObjectImpactType;
import com.gzc.just.play.last.war.game.MoveState;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ç§»å¨ç®¡çå?
 * å¯¹åºC++ä¸­çCSSMoveMgr
 */
public class MoveManager {
    private static final Logger logger = LoggerFactory.getLogger(MoveManager.class);
    
    private final Battle battle;
    
    // ç§»å¨å¯¹è±¡
    private final Map<Long, MoveObject> moveObjects = new ConcurrentHashMap<>();
    
    // ç§»å¨ç½æ ¼
    private final int gridWidth;
    private final int gridHeight;
    private final float cellSize;
    private final List<MoveObject>[][] moveGrid;
    
    public MoveManager(Battle battle) {
        this.battle = battle;
        
        // åå§åç§»å¨ç½æ ¼ï¼åè®¾å°å¾å¤§å°ä¸?0000x10000ï¼æ¯ä¸ªæ ¼å­?00ï¼?
        this.gridWidth = 20;
        this.gridHeight = 20;
        this.cellSize = 500.0f;
        this.moveGrid = new List[gridWidth][gridHeight];
        
        // åå§åç½æ ?
        for (int x = 0; x < gridWidth; x++) {
            for (int y = 0; y < gridHeight; y++) {
                moveGrid[x][y] = new ArrayList<>();
            }
        }
    }
    
    /**
     * åå§åç§»å¨ç³»ç»?
     */
    public void initialize() {
        // å°æææ¸¸æå¯¹è±¡æ·»å å°ç§»å¨ç³»ç»
        for (GameUnit unit : battle.getGameObjectMap().values()) {
            if (unit instanceof MoveObject) {
                addMoveObject((MoveObject) unit);
            }
        }
    }
    
    /**
     * æ´æ°ç§»å¨
     */
    public void update() {
        // æ´æ°ææç§»å¨å¯¹è±?
        moveObjects.values().forEach(this::updateMoveObject);
        
        // å¤çç¢°ææ£æµ?
        processCollisions();
    }
    
    /**
     * æ·»å ç§»å¨å¯¹è±¡
     */
    public void addMoveObject(MoveObject obj) {
        moveObjects.put((long) obj.hashCode(), obj);
        
        // æ·»å å°ç½æ ?
        int gridX = (int) (obj.getCollisionVector().x / cellSize);
        int gridY = (int) (obj.getCollisionVector().y / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            moveGrid[gridX][gridY].add(obj);
        }
    }
    
    /**
     * ç§»é¤ç§»å¨å¯¹è±¡
     */
    public void removeMoveObject(MoveObject obj) {
        moveObjects.remove(obj.hashCode());
        
        // ä»ç½æ ¼ä¸­ç§»é¤
        int gridX = (int) (obj.getCollisionVector().x / cellSize);
        int gridY = (int) (obj.getCollisionVector().y / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            moveGrid[gridX][gridY].remove(obj);
        }
    }
    
    /**
     * æ´æ°ç§»å¨å¯¹è±¡
     */
    private void updateMoveObject(MoveObject obj) {
        // æ£æ¥ä½ç½®æ¯å¦åå?
        if (obj instanceof GameUnit) {
            GameUnit unit = (GameUnit) obj;
            
            int oldGridX = (int) (unit.getPosition().x / cellSize);
            int oldGridY = (int) (unit.getPosition().z / cellSize);
            
            int newGridX = (int) (unit.getPosition().x / cellSize);
            int newGridY = (int) (unit.getPosition().z / cellSize);
            
            // å¦æä½ç½®ååï¼æ´æ°ç½æ ?
            if (oldGridX != newGridX || oldGridY != newGridY) {
                if (oldGridX >= 0 && oldGridX < gridWidth && oldGridY >= 0 && oldGridY < gridHeight) {
                    moveGrid[oldGridX][oldGridY].remove(obj);
                }
                
                if (newGridX >= 0 && newGridX < gridWidth && newGridY >= 0 && newGridY < gridHeight) {
                    moveGrid[newGridX][newGridY].add(obj);
                }
            }
        }
    }
    
    /**
     * å¤çç¢°ææ£æµ?
     */
    private void processCollisions() {
        // å¯¹æ¯ä¸ªç§»å¨å¯¹è±¡ï¼æ£æ¥ä¸å¶ä»å¯¹è±¡çç¢°æ?
        moveObjects.values().forEach(obj1 -> {
            if (!obj1.canImpact()) {
                return;
            }
            
            // è·åå¯¹è±¡å¨å´çç½æ ?
            int gridX = (int) (obj1.getCollisionVector().x / cellSize);
            int gridY = (int) (obj1.getCollisionVector().y / cellSize);
            
            int startX = Math.max(0, gridX - 1);
            int endX = Math.min(gridWidth - 1, gridX + 1);
            int startY = Math.max(0, gridY - 1);
            int endY = Math.min(gridHeight - 1, gridY + 1);
            
            // æ£æ¥å¨å´ç½æ ¼ä¸­çå¯¹è±?
            for (int x = startX; x <= endX; x++) {
                for (int y = startY; y <= endY; y++) {
                    for (MoveObject obj2 : moveGrid[x][y]) {
                        if (obj1 == obj2 || !obj2.canImpact()) {
                            continue;
                        }
                        
                        // æ£æ¥ç¢°æ?
                        if (checkCollision(obj1, obj2)) {
                            // å¤çç¢°æ
                            handleCollision(obj1, obj2);
                        }
                    }
                }
            }
        });
    }
    
    /**
     * æ£æ¥ä¸¤ä¸ªå¯¹è±¡æ¯å¦ç¢°æ?
     */
    private boolean checkCollision(MoveObject obj1, MoveObject obj2) {
        return obj1.getCollisionSphere().intersects(obj2.getCollisionSphere());
    }
    
    /**
     * å¤çç¢°æ
     */
    private void handleCollision(MoveObject obj1, MoveObject obj2) {
        // æ ¹æ®ç¢°æç±»åå¤ç
        MoveObjectImpactType type1 = obj1.getImpactType();
        MoveObjectImpactType type2 = obj2.getImpactType();
        
        // å¦ææ¯ä¸ªä½ç¢°æï¼åªå¤çä¸¤ä¸ªå¯¹è±?
        if (type1 == MoveObjectImpactType.INDIVIDUAL && type2 == MoveObjectImpactType.INDIVIDUAL) {
            processIndividualCollision(obj1, obj2);
        }
        // å¦ææ¯ç¾¤ä½ç¢°æï¼å¤çå½±åèå´åçææå¯¹è±?
        else if (type1 == MoveObjectImpactType.GROUP || type2 == MoveObjectImpactType.GROUP) {
            MoveObject source = (type1 == MoveObjectImpactType.GROUP) ? obj1 : obj2;
            MoveObject target = (type1 == MoveObjectImpactType.GROUP) ? obj2 : obj1;
            
            processGroupCollision(source, target);
        }
        // å¦ææ¯å¨ä½ç¢°æï¼å¤çææåå½±åçå¯¹è±?
        else if (type1 == MoveObjectImpactType.ALL || type2 == MoveObjectImpactType.ALL) {
            MoveObject source = (type1 == MoveObjectImpactType.ALL) ? obj1 : obj2;
            MoveObject target = (type1 == MoveObjectImpactType.ALL) ? obj2 : obj1;
            
            processAllCollision(source, target);
        }
    }
    
    /**
     * å¤çä¸ªä½ç¢°æ
     */
    private void processIndividualCollision(MoveObject obj1, MoveObject obj2) {
        // å¦æå¯¹è±¡æ¯GameUnitï¼å¯ä»¥å¤çæ¸¸æé»è¾
        if (obj1 instanceof GameUnit && obj2 instanceof GameUnit) {
            GameUnit unit1 = (GameUnit) obj1;
            GameUnit unit2 = (GameUnit) obj2;
            
            // å¤çé»æ¡
            if (unit1.getMoveState() == MoveState.RUNNING) {
                unit1.onMoveBlock();
            }
            
            if (unit2.getMoveState() == MoveState.RUNNING) {
                unit2.onMoveBlock();
            }
        }
    }
    
    /**
     * å¤çç¾¤ä½ç¢°æ
     */
    private void processGroupCollision(MoveObject source, MoveObject target) {
        // å®ç°ç¾¤ä½ç¢°æé»è¾
        // ä¾å¦ï¼æè½å½±åèå´åçå¤ä¸ªæäº?
    }
    
    /**
     * å¤çå¨ä½ç¢°æ
     */
    private void processAllCollision(MoveObject source, MoveObject target) {
        // å®ç°å¨ä½ç¢°æé»è¾
        // ä¾å¦ï¼å¨å¾æè½ææ?
    }
    
    /**
     * å¯»è·¯ç®æ³
     */
    public List<Vector3D> findPath(Vector3D start, Vector3D end, GameUnit unit) {
        // ç®åçA*ç®æ³å®ç°
        List<Vector3D> path = new ArrayList<>();
        
        // æ£æ¥èµ·ç¹åç»ç¹æ¯å¦ææ
        if (!isValidPosition(start) || !isValidPosition(end)) {
            return path;
        }
        
        // å¦æèµ·ç¹åç»ç¹å¾è¿ï¼ç´æ¥è¿å
        if (start.distanceTo(end) < 100) {
            path.add(end);
            return path;
        }
        
        // è¿éåºè¯¥å®ç°å®æ´çA*ç®æ³
        // ä¸ºäºç®åï¼æä»¬åªå®ç°ä¸ä¸ªç´çº¿è·¯å¾?
        path.add(end);
        
        return path;
    }
    
    /**
     * æ£æ¥ä½ç½®æ¯å¦ææ?
     */
    private boolean isValidPosition(Vector3D pos) {
        // æ£æ¥æ¯å¦å¨å°å¾èå´å?
        return pos.x >= 0 && pos.x <= 10000 && pos.z >= 0 && pos.z <= 10000;
    }
}

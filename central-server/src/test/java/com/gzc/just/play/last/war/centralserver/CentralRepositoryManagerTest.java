package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.character.repository.CharacterRepository;
import com.gzc.just.play.last.war.centralserver.character.service.CharacterService;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildMemberRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildRepository;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.inventory.repository.InventoryRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.ItemRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.ItemStackRepository;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestRepository;
import com.gzc.just.play.last.war.centralserver.repository.CentralPlayerRepository;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;

/** central 侧 Repository 依赖型 Manager / Service 的定向单测（场景 C1.1）。 */
class CentralRepositoryManagerTest {

    /** GuildManager 的异步入口与同步成员操作。 */
    @Test
    void shouldCoverGuildManager() {
        GuildRepository guildRepository = mock(GuildRepository.class);
        GuildMemberRepository memberRepository = mock(GuildMemberRepository.class);
        CentralPlayerRepository playerRepository = mock(CentralPlayerRepository.class);
        GuildManager manager = new GuildManager(guildRepository, memberRepository, playerRepository);

        assertDoesNotThrow(() -> manager.createGuild(1L, "guild", "desc"));
        assertDoesNotThrow(() -> manager.joinGuild(1L, 1L));
        assertDoesNotThrow(() -> manager.leaveGuild(1L));
        assertDoesNotThrow(() -> manager.getPlayerGuild(1L));
        assertDoesNotThrow(() -> manager.upgradeGuild(1L));
        assertDoesNotThrow(() -> manager.kickMember(1L, 2L));
        assertDoesNotThrow(() -> manager.promoteMember(1L, 2L));
        assertDoesNotThrow(() -> manager.demoteMember(1L, 2L));
        manager.setActorExecutor(mock(Executor.class));
        assertNotNull(manager);
    }

    /** InventoryManager 的背包 / 道具操作。 */
    @Test
    void shouldCoverInventoryManager() {
        InventoryRepository inventoryRepository = mock(InventoryRepository.class);
        ItemStackRepository stackRepository = mock(ItemStackRepository.class);
        ItemRepository itemRepository = mock(ItemRepository.class);
        InventoryManager manager = new InventoryManager(inventoryRepository, stackRepository, itemRepository);

        assertDoesNotThrow(() -> manager.initializePlayerInventory(1L));
        assertDoesNotThrow(() -> manager.hasItem(1L, 1L, 1));
        assertDoesNotThrow(() -> manager.useItem(1L, 1L, 1, 2L));
        assertDoesNotThrow(() -> manager.addItem(1L, 1L, 1));
        assertDoesNotThrow(() -> manager.removeItem(1L, 1L, 1));
        assertDoesNotThrow(() -> manager.getPlayerInventory(1L));
        assertDoesNotThrow(() -> manager.getPlayerItems(1L));
        manager.setActorExecutor(mock(Executor.class));
        assertNotNull(manager);
    }

    /** QuestManager 的任务初始化、接取 / 完成 / 放弃与进度更新。 */
    @Test
    void shouldCoverQuestManager() {
        QuestRepository questRepository = mock(QuestRepository.class);
        QuestProgressRepository progressRepository = mock(QuestProgressRepository.class);
        StatusRepository statusRepository = mock(StatusRepository.class);
        StatusCache statusCache = mock(StatusCache.class);
        QuestManager manager = new QuestManager(questRepository, progressRepository, statusRepository, statusCache);

        assertDoesNotThrow(() -> manager.initializePlayerQuests(1L));
        assertDoesNotThrow(() -> manager.getPlayerQuests(1L));
        assertDoesNotThrow(() -> manager.acceptQuest(1L, 1L));
        assertDoesNotThrow(() -> manager.completeQuest(1L, 1L));
        assertDoesNotThrow(() -> manager.abandonQuest(1L, 1L));
        assertDoesNotThrow(() -> manager.updateQuestProgress(1L, "KILL", 1));
        manager.setActorExecutor(mock(Executor.class));
        assertNotNull(manager);
    }

    /** CharacterService 的 CRUD 与查询入口（@Inject 字段用反射注入 mock）。 */
    @Test
    void shouldCoverCharacterService() throws Exception {
        CharacterService service = new CharacterService();
        Field field = CharacterService.class.getDeclaredField("characterRepository");
        field.setAccessible(true);
        field.set(service, mock(CharacterRepository.class));

        assertDoesNotThrow(() -> service.createCharacter(1L, "neo", 1));
        assertDoesNotThrow(() -> service.getUserCharacters(1L));
        assertDoesNotThrow(() -> service.getCharacter(1L));
        assertDoesNotThrow(() -> service.updateCharacter(
            new com.gzc.just.play.last.war.centralserver.character.model.Character()));
        assertDoesNotThrow(() -> service.setMainCharacter(1L, 1L));
        assertDoesNotThrow(() -> service.getMainCharacter(1L));
        assertDoesNotThrow(() -> service.addCharacterExp(1L, 100L));
        assertDoesNotThrow(() -> service.addCharacterStat(1L, "attack", 10));
        assertDoesNotThrow(() -> service.deleteCharacter(1L, 1L));
        assertDoesNotThrow(() -> service.getStrongestCharacter(1L));
        assertNotNull(service);
    }
}

package dev.sited;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.ItemComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.TileItem;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
public class SightingMenuTest
{
    private final Client client = mock(Client.class);
    private final WorldView view = mock(WorldView.class);
    private final Menu menu = mock(Menu.class);
    private final MenuEntry added = mock(MenuEntry.class, RETURNS_SELF);
    private final MenuOpened event = new MenuOpened();
    private final NPC dragon = mock(NPC.class);
    private final IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
    private final List<Sighting> clicks = new ArrayList<>();
    private final SightingMenu sharing = new SightingMenu(client, clicks::add);

    @Before
    public void setUp()
    {
        when(client.getWorld()).thenReturn(420);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
        when(client.getTopLevelWorldView()).thenReturn(view);
        when(client.getMenu()).thenReturn(menu);
        when(menu.getMenuEntries()).thenReturn(new MenuEntry[0]);
        when(menu.createMenuEntry(1)).thenReturn(added);
        when(view.isTopLevel()).thenReturn(true);
        doReturn(npcs).when(view).npcs();
        when(npcs.byIndex(0)).thenReturn(dragon);
        when(dragon.getId()).thenReturn(NpcID.II_IMPLING_TYPE_10);
        when(dragon.getWorldLocation()).thenReturn(new WorldPoint(3093, 3244, 0));
        MenuEntry item = mock(MenuEntry.class);
        when(item.getNpc()).thenReturn(dragon);
        when(item.getType()).thenReturn(MenuAction.NPC_FIRST_OPTION);
        event.setMenuEntries(new MenuEntry[]{item, item});
    }

    private Consumer<MenuEntry> open()
    {
        sharing.addEntries(event);
        assertTrue(clicks.isEmpty());
        verify(menu, times(1)).createMenuEntry(1);
        verify(added).setType(MenuAction.RUNELITE_LOW_PRIORITY);
        verify(added).setOption("Share sighting");
        ArgumentCaptor<Consumer<MenuEntry>> callback = ArgumentCaptor.forClass(Consumer.class);
        verify(added).onClick(callback.capture());
        return callback.getValue();
    }

    @Test
    public void oneManualActionUsesUpdatedLocation()
    {
        Consumer<MenuEntry> action = open();
        when(dragon.getWorldLocation()).thenReturn(new WorldPoint(3113, 3244, 0));
        action.accept(added);
        assertEquals("E of Draynor bank", clicks.get(0).location());
    }

    @Test
    public void noReportAfterDespawnOrHop()
    {
        Consumer<MenuEntry> action = open();
        when(npcs.byIndex(0)).thenReturn(null);
        action.accept(added);
        assertNull(clicks.get(0));
        when(npcs.byIndex(0)).thenReturn(dragon);
        when(client.getWorld()).thenReturn(421);
        action.accept(added);
        assertNull(clicks.get(1));
    }

    @Test
    public void unsafeOrPrivateContextsDoNotOfferSharing()
    {
        when(view.isInstance()).thenReturn(true);
        sharing.addEntries(event);
        when(view.isInstance()).thenReturn(false);
        when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.PVP));
        sharing.addEntries(event);
        when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
        when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(1);
        sharing.addEntries(event);
        verifyNoInteractions(menu);
    }

    @Test
    public void ordinaryNpcsDoNotOfferSharing()
    {
        when(dragon.getId()).thenReturn(NpcID.GOBLIN);
        sharing.addEntries(event);
        verifyNoInteractions(menu);
    }

    private Tile target(MenuAction type, int id)
    {
        Scene scene = mock(Scene.class);
        Tile tile = mock(Tile.class);
        when(view.getScene()).thenReturn(scene);
        when(scene.getTiles()).thenReturn(new Tile[][][]{{{tile}}});
        when(tile.getWorldLocation()).thenReturn(new WorldPoint(3093, 3244, 0));
        MenuEntry item = mock(MenuEntry.class);
        when(item.getType()).thenReturn(type);
        when(item.getIdentifier()).thenReturn(id);
        event.setMenuEntries(new MenuEntry[]{item});
        return tile;
    }

    @Test
    public void firstShareRequiresConfirmationAndChecksAgain()
    {
        List<Runnable> prompts = new ArrayList<>();
        new SightingMenu(client, prompts::add, clicks::add, ignored -> fail(), null).addEntries(event);
        verify(added).setOption("Share sighting");
        ArgumentCaptor<Consumer<MenuEntry>> action = ArgumentCaptor.forClass(Consumer.class);
        verify(added).onClick(action.capture());
        action.getValue().accept(added);
        assertTrue(clicks.isEmpty());
        prompts.get(0).run();
        assertEquals("Dragon impling", clicks.get(0).title());
        action.getValue().accept(added);
        when(npcs.byIndex(0)).thenReturn(null);
        prompts.get(1).run();
        assertNull(clicks.get(1));
    }

    @Test
    public void treePracticeNeverConnectsOrPosts()
    {
        Tile tile = target(MenuAction.EXAMINE_OBJECT, ObjectID.TREE);
        GameObject object = mock(GameObject.class);
        when(tile.getGameObjects()).thenReturn(new GameObject[]{object});
        when(object.getId()).thenReturn(ObjectID.TREE);
        ObjectComposition tree = mock(ObjectComposition.class);
        when(tree.getName()).thenReturn("Tree");
        when(client.getObjectDefinition(ObjectID.TREE)).thenReturn(tree);
        List<String> chat = new ArrayList<>();
        new SightingMenu(client, ignored -> fail(), ignored -> fail(), chat::add, null).addEntries(event);
        verify(added).setOption("Test sighting");
        verify(added, never()).setOption("Share sighting");
        ArgumentCaptor<Consumer<MenuEntry>> action = ArgumentCaptor.forClass(Consumer.class);
        verify(added).onClick(action.capture());
        action.getValue().accept(added);
        assertTrue(chat.get(0).contains("Nothing posted"));
    }

    @Test
    public void publicGroundItemsOnly()
    {
        Tile tile = target(MenuAction.GROUND_ITEM_THIRD_OPTION, ItemID.COINS);
        TileItem item = mock(TileItem.class);
        when(item.getId()).thenReturn(ItemID.COINS);
        when(tile.getGroundItems()).thenReturn(List.of(item));
        when(item.getQuantity()).thenReturn(10000);
        when(item.getDespawnTime()).thenReturn(150);
        when(item.isPrivate()).thenReturn(true);
        sharing.addEntries(event);
        when(item.isPrivate()).thenReturn(false);
        when(item.getOwnership()).thenReturn(TileItem.OWNERSHIP_SELF);
        sharing.addEntries(event);
        verifyNoInteractions(menu);
        when(item.getOwnership()).thenReturn(TileItem.OWNERSHIP_NONE);
        when(item.getVisibleTime()).thenReturn(50);
        sharing.addEntries(event);
        when(item.getVisibleTime()).thenReturn(0);
        when(item.getQuantity()).thenReturn(9999);
        ItemComposition coins = mock(ItemComposition.class);
        when(coins.getName()).thenReturn("Coins");
        when(client.getItemDefinition(ItemID.COINS)).thenReturn(coins);
        sharing.addEntries(event);
        verifyNoInteractions(menu);
        when(item.getQuantity()).thenReturn(10000);
        Consumer<MenuEntry> action = open();
        action.accept(added);
        assertEquals("10,000 × Coins", clicks.get(0).title());
        assertEquals(45000, clicks.get(0).lifetime());
        when(item.isPrivate()).thenReturn(true);
        action.accept(added);
        assertNull(clicks.get(1));
    }

    @Test
    public void playersAndInventoryNotOffered()
    {
        target(MenuAction.PLAYER_FIRST_OPTION, 1);
        sharing.addEntries(event);
        target(MenuAction.EXAMINE_ITEM, ItemID.COINS);
        sharing.addEntries(event);
        verifyNoInteractions(menu);
    }

    @Test
    public void starMustStillBeOnItsTile()
    {
        Scene scene = mock(Scene.class);
        Tile tile = mock(Tile.class);
        GameObject star = mock(GameObject.class);
        when(view.getScene()).thenReturn(scene);
        when(scene.getTiles()).thenReturn(new Tile[][][]{{{tile}}});
        when(tile.getGameObjects()).thenReturn(new GameObject[]{null, star});
        when(star.getId()).thenReturn(ObjectID.STAR_SIZE_SIX_STAR);
        when(star.getWorldLocation()).thenReturn(new WorldPoint(3182, 3371, 0));
        MenuEntry mine = mock(MenuEntry.class);
        when(mine.getType()).thenReturn(MenuAction.GAME_OBJECT_FIRST_OPTION);
        when(mine.getIdentifier()).thenReturn(ObjectID.STAR_SIZE_SIX_STAR);
        event.setMenuEntries(new MenuEntry[]{mine});
        Consumer<MenuEntry> action = open();
        action.accept(added);
        assertEquals(6, clicks.get(0).tier);
        when(tile.getGameObjects()).thenReturn(new GameObject[0]);
        action.accept(added);
        assertNull(clicks.get(1));
    }
}

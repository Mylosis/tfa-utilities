package com.tfautilities.ocellus;

import com.tfautilities.TfaUtilitiesConfig;
import com.tfautilities.TfaUtilitiesPlugin;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Collection;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.KeyManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.HotkeyListener;

@Singleton
public class OcellusTracker extends Overlay
{
	private static final String OVERHEAD_VISIBLE = "overheadVisible";
	private static final int TRANSITION_LIMIT = 16;
	private static final WorldPoint ARENA_CENTRE = new WorldPoint(4127, 5673, 1);
	private static final Set<Integer> OTHER_BOSS_ROOMS = Set.of(16471, 16214, 16215, 16216, 16726, 16727, 16728);

	private final Client client;
	private final ClientThread clientThread;
	private final TfaUtilitiesConfig config;
	private final OverlayManager overlays;
	private final OcellusMetronome metronome;
	private final KeyManager keys;
	private final ChatMessageManager messages;
	private final ConfigManager settings;
	private HotkeyListener hotkey;
	private boolean playerRequested;
	private NPC boss;
	private int start = -1;
	private boolean blocked;
	private Point quadrant;
	private Censer destination;
	private LocalPoint centre;
	private long fadeStartNanos;

	@Inject
	OcellusTracker(TfaUtilitiesPlugin plugin, Client client, TfaUtilitiesConfig config, OverlayManager overlays,
		OcellusMetronome metronome, ClientThread clientThread, KeyManager keys, ChatMessageManager messages,
		ConfigManager settings)
	{
		super(plugin);
		this.client = client;
		this.clientThread = clientThread;
		this.config = config;
		this.overlays = overlays;
		this.metronome = metronome;
		this.keys = keys;
		this.messages = messages;
		this.settings = settings;
		setLayer(OverlayLayer.ABOVE_SCENE);
		setPosition(OverlayPosition.DYNAMIC);
	}

	public void startUp()
	{
		overlays.add(this);
		overlays.add(metronome);
	}

	public void shutDown()
	{
		overlays.remove(this);
		overlays.remove(metronome);
		disableHotkey();
		metronome.stop();
		reset();
	}

	private void enableHotkey()
	{
		if (hotkey != null) return;
		playerRequested = !Keybind.NOT_SET.equals(config.overheadHotkey())
			&& Boolean.parseBoolean(settings.getConfiguration(TfaUtilitiesConfig.GROUP, OVERHEAD_VISIBLE));
		hotkey = new HotkeyListener(config::overheadHotkey)
		{
			@Override
			public void hotkeyPressed()
			{
				clientThread.invoke(() -> togglePlayer(this));
			}
		};
		keys.registerKeyListener(hotkey);
	}

	private void togglePlayer(HotkeyListener source)
	{
		if (hotkey != source || !config.ocellusMetronome() || client.getGameState() != GameState.LOGGED_IN) return;
		playerRequested = !playerRequested;
		settings.setConfiguration(TfaUtilitiesConfig.GROUP, OVERHEAD_VISIBLE, playerRequested);
		if (!playerRequested) metronome.hidePlayer();
		if (config.overheadToggleChat())
		{
			messages.queue(QueuedMessage.builder().type(ChatMessageType.GAMEMESSAGE)
				.runeLiteFormattedMessage("[TFA] Overhead Metronome " + (playerRequested ? "on." : "off."))
				.build());
		}
	}

	private void disableHotkey()
	{
		if (hotkey == null) return;
		keys.unregisterKeyListener(hotkey);
		hotkey = null;
		playerRequested = false;
		metronome.hidePlayer();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (TfaUtilitiesConfig.GROUP.equals(event.getGroup())
			&& (event.getKey() == null || "ocellusMetronome".equals(event.getKey()) || "overheadHotkey".equals(event.getKey())))
		{
			clientThread.invoke(this::disableHotkey);
		}
	}

	private void reset()
	{
		boss = null;
		start = -1;
		blocked = false;
		quadrant = null;
		destination = null;
		centre = null;
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		clientThread.invoke(this::clearRoom);
	}

	private void clearRoom()
	{
		disableHotkey();
		metronome.hide();
		reset();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOADING)
		{
			metronome.leaveRoom();
			reset();
		}
		else if (event.getGameState() != GameState.LOGGED_IN)
		{
			clearRoom();
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (event.getActor() instanceof Player && event.getActor() == client.getLocalPlayer())
		{
			metronome.playerDied();
		}
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		if (boss == null || (start < 0 && quadrant == null) || event.getGameObject().getWorldView() != boss.getWorldView())
		{
			return;
		}
		int id = event.getGameObject().getId();
		if (id == ObjectID.TFA_OCELLUS_QUADRANT_WALL_ACTIVE || id == ObjectID.TFA_OCELLUS_QUADRANT_WALL_INACTIVE)
		{
			blocked = true;
			quadrant = null;
			destination = null;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		Player player = client.getLocalPlayer();
		WorldView world = client.getTopLevelWorldView();
		GameState state = client.getGameState();
		boolean loggedIn = state == GameState.LOGGED_IN;
		if (loggedIn && config.ocellusMetronome()) enableHotkey();
		else if (state != GameState.LOADING) disableHotkey();

		int region = loggedIn ? bossRoom(player, world) : -1;
		boolean ocellus = region == 16472;
		boolean markerEnabled = ocellus && config.ocellusTransition();
		Set<MetronomeBoss> selected = region != -1 && config.bossMetronome() ? config.metronomeBosses() : Set.of();
		boolean showBoss = ocellus ? selected.contains(MetronomeBoss.OCELLUS) : !selected.isEmpty();
		NPC current = markerEnabled || showBoss ? findBoss(world, ocellus, selected) : null;
		metronome.tick(showBoss ? current : null, playerRequested, loggedIn ? player : null, region != -1);
		boolean marker = transition(markerEnabled ? current : null, client.getTickCount());
		destination = null;
		if (!marker)
		{
			quadrant = null;
			return;
		}
		boolean showIcon = config.ocellusMarkerIcon();
		if (quadrant != null && !showIcon) return;
		WorldView view = current.getWorldView();
		if (quadrant == null)
		{
			Collection<WorldPoint> copies = WorldPoint.toLocalInstance(view, ARENA_CENTRE);
			if (copies.size() != 1) return;
			centre = LocalPoint.fromWorld(view, copies.iterator().next());
			if (centre == null) return;
		}
		Tile[][] tiles = view.getScene().getTiles()[view.getPlane()];
		if (quadrant == null)
		{
			quadrant = config.ocellusCenser().opposite(tiles, centre.getSceneX(), centre.getSceneY());
			if (quadrant != null)
			{
				fadeStartNanos = System.nanoTime();
			}
		}
		if (showIcon && quadrant != null)
		{
			destination = Censer.inQuadrant(tiles, centre.getSceneX(), centre.getSceneY(), quadrant);
		}
	}

	private int bossRoom(Player player, WorldView view)
	{
		if (!config.ocellusTransition() && !config.ocellusMetronome() && !config.bossMetronome())
		{
			return -1;
		}
		if (view == null || !view.isInstance() || player == null || player.getWorldView() != view
			|| player.getLocalLocation() == null)
		{
			return -1;
		}
		WorldPoint room = WorldPoint.fromLocalInstance(client, player.getLocalLocation());
		if (room == null) return -1;
		int region = room.getRegionID();
		if (region == 16472) return room.getPlane() == 1 ? region : -1;
		return OTHER_BOSS_ROOMS.contains(region) ? region : -1;
	}

	private NPC findBoss(WorldView view, boolean ocellus, Set<MetronomeBoss> selected)
	{
		NPC current = null;
		for (NPC npc : view.npcs())
		{
			int id = npc.getId();
			MetronomeBoss target = MetronomeBoss.fromNpc(id);
			if (target == MetronomeBoss.OCELLUS)
			{
				if (!ocellus) continue;
				if (id == NpcID.TFA_OCELLUS_P3) return npc;
				if (current == null || id == NpcID.TFA_OCELLUS_P2) current = npc;
			}
			else if (!ocellus && target != null && selected.contains(target) && !npc.isDead())
			{
				return npc;
			}
		}
		return current;
	}

	boolean transition(NPC current, int tick)
	{
		if (current == null || current.getId() != NpcID.TFA_OCELLUS_P1)
		{
			reset();
			return false;
		}
		if (boss != current)
		{
			reset();
			boss = current;
		}
		if (start < 0)
		{
			int scale = boss.getHealthScale();
			int ratio = boss.getHealthRatio();
			if ((scale > 0 && ratio == 0) || boss.getAnimation() == AnimationID.NPC_OCELLUS_PHASE1_TRANSFORMATION)
			{
				start = tick;
			}
			else
			{
				return !blocked && scale > 0 && ratio > 0 && ratio * 100 <= scale * config.ocellusMarkerHealth();
			}
		}
		return !blocked && transforming(tick);
	}

	private boolean transforming(int tick)
	{
		return start >= 0 && tick >= start && tick - start < TRANSITION_LIMIT;
	}

	public boolean hasMarker()
	{
		return quadrant != null && boss != null && boss.getId() == NpcID.TFA_OCELLUS_P1 && config.ocellusTransition();
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (hasMarker())
		{
			config.ocellusMarkerStyle().render(graphics, client, centre, boss.getWorldView().getPlane(),
				quadrant, config.ocellusMarkerColor(),
				System.nanoTime() - fadeStartNanos, QuadrantStyle.FADE_MILLIS,
				config.ocellusMarkerIcon() ? destination : null);
		}
		return null;
	}
}

package com.tfautilities.encounter;

import com.tfautilities.TfaUtilitiesConfig;
import com.tfautilities.TfaUtilitiesPlugin;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;

@Singleton
public class RoomExitPreview extends Overlay
{
	private static final int XARTH = 16726;
	private static final Map<Integer, WorldPoint> SPAWNS = Map.of(
		16727, new WorldPoint(4184, 5599, 0),
		16216, new WorldPoint(4067, 5663, 0),
		XARTH, new WorldPoint(4183, 5535, 0));
	private static final BasicStroke BORDER = new BasicStroke(4f);
	private static final BasicStroke LINE = new BasicStroke(2f);
	private static final Font COUNTDOWN = FontManager.getRunescapeBoldFont();
	private static final int LABEL_GAP = 20;
	private static final int RING_MARGIN = 12;
	private static final int NAVIGATOR_HEIGHT = 90;
	private static final int BLADE_X = 64;
	private static final int BLADE_Z = -179;
	private static final int BLADE_HEIGHT = 260;

	private final Client client;
	private final ClientThread thread;
	private final TfaUtilitiesConfig config;
	private final OverlayManager overlays;
	private int credits = -1;
	private WorldView scene;
	private LocalPoint target;
	private NPC dyingBoss;
	private int plane;
	private int lastTick;
	private int payoutTick;
	private int spawnTick = -1;
	private int cachedNumber = -1;
	private FontRenderContext cachedContext;
	private Shape digit;
	private Rectangle ink;
	private BufferedImage marker;
	private boolean labelBelow;

	@Inject
	RoomExitPreview(TfaUtilitiesPlugin plugin, Client client, ClientThread thread, TfaUtilitiesConfig config,
		OverlayManager overlays)
	{
		super(plugin);
		this.client = client;
		this.thread = thread;
		this.config = config;
		this.overlays = overlays;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.UNDER_WIDGETS);
		setPriority(PRIORITY_HIGH);
	}

	public void startUp()
	{
		overlays.add(this);
	}

	public void shutDown()
	{
		overlays.remove(this);
		reset();
	}

	private void reset()
	{
		credits = -1;
		scene = null;
		clearTarget();
	}

	private void clearTarget()
	{
		target = null;
		dyingBoss = null;
		spawnTick = -1;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		reset();
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		thread.invoke(this::reset);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (TfaUtilitiesConfig.GROUP.equals(event.getGroup())
			&& (event.getKey() == null || "roomExitPreview".equals(event.getKey())))
		{
			thread.invoke(this::reset);
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		NPC npc = event.getNpc();
		if (target != null && npc.getWorldView() == scene
			&& (npc.getId() == NpcID.TFA_ROOM_NAVIGATOR || npc.getId() == NpcID.TFA_BLADE_NPC_VAULT_ENTRY))
		{
			clearTarget();
		}
	}

	private boolean eligible(WorldView view)
	{
		return config.roomExitPreview() && client.getGameState() == GameState.LOGGED_IN
			&& view != null && view.isInstance() && client.getVarbitValue(VarbitID.TFA_CLIENT_SPECTATE_MODE) == 0;
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		WorldView view = client.getTopLevelWorldView();
		Player me = client.getLocalPlayer();
		if (!eligible(view) || me == null || me.isDead() || me.getWorldView() != view || me.getLocalLocation() == null)
		{
			reset();
			return;
		}
		if (scene != view || plane != view.getPlane())
		{
			reset();
			scene = view;
			plane = view.getPlane();
		}
		lastTick = client.getTickCount();
		if (target != null && lastTick - payoutTick >= (dyingBoss == null ? 4 : 18)) clearTarget();
		if (dyingBoss != null && spawnTick == -1)
		{
			trackBladeSpawn();
		}
		int previous = credits;
		credits = client.getVarbitValue(VarbitID.TFA_SUPPLY_POINTS);
		if (previous < 0 || credits <= previous) return;

		WorldPoint here = WorldPoint.fromLocalInstance(client, me.getLocalLocation());
		if (here == null) return;
		int region = here.getRegionID();
		if (region == 16472 && here.getPlane() == 1)
		{
			for (NPC npc : view.npcs())
			{
				if (npc.getId() == NpcID.TFA_OCELLUS_P3 && npc.isDead())
				{
					target = npc.getLocalLocation();
					if (target == null) return;
					dyingBoss = npc;
					payoutTick = lastTick;
					spawnTick = -1;
					trackBladeSpawn();
					return;
				}
			}
			return;
		}

		WorldPoint spawn = SPAWNS.get(region);
		if (spawn == null || here.getPlane() != spawn.getPlane()) return;
		Collection<WorldPoint> copies = WorldPoint.toLocalInstance(view, spawn);
		if (copies.size() != 1) return;
		target = LocalPoint.fromWorld(view, copies.iterator().next());
		dyingBoss = null;
		payoutTick = lastTick;
		spawnTick = lastTick + (region == XARTH ? 2 : 3);
	}

	private void trackBladeSpawn()
	{
		int delay = lastTick - payoutTick;
		if (delay > 3)
		{
			spawnTick = 0;
		}
		else if (dyingBoss.getAnimation() == AnimationID.NPC_OCELLUS_PHASE3_DEATH)
		{
			spawnTick = delay == 0 || delay == 3 ? lastTick + 14 : 0;
		}
	}

	private boolean showingRing()
	{
		return target != null && (dyingBoss == null || lastTick - payoutTick >= 12);
	}

	int ticksRemaining()
	{
		return showingRing() ? Math.max(0, spawnTick - lastTick) : 0;
	}

	LocalPoint visibleTarget()
	{
		if (!showingRing() || scene != client.getTopLevelWorldView()
			|| !eligible(scene) || plane != scene.getPlane()) return null;
		return target;
	}

	public static Point projectBlade(Client client, LocalPoint origin, int plane, int yaw)
	{
		float sin = Perspective.SINEF[yaw];
		float cos = Perspective.COSINEF[yaw];
		int x = origin.getX() + Math.round(BLADE_X * cos + BLADE_Z * sin);
		int y = origin.getY() + Math.round(BLADE_Z * cos - BLADE_X * sin);
		return Perspective.localToCanvas(client, x, y, Perspective.getTileHeight(client, origin, plane) - BLADE_HEIGHT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (target == null) return null;
		LocalPoint origin = visibleTarget();
		if (origin == null) return null;
		Point point = dyingBoss == null
			? Perspective.localToCanvas(client, origin, plane, NAVIGATOR_HEIGHT)
			: projectBlade(client, origin, plane, dyingBoss.getCurrentOrientation());
		if (point == null) return null;
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.clipRect(client.getViewportXOffset(), client.getViewportYOffset(),
				client.getViewportWidth(), client.getViewportHeight());
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			drawMarker(g, point, ticksRemaining());
		}
		finally
		{
			g.dispose();
		}
		return null;
	}

	private void drawMarker(Graphics2D g, Point point, int remaining)
	{
		FontRenderContext context = g.getFontRenderContext();
		if (remaining != cachedNumber || !context.equals(cachedContext))
		{
			cachedNumber = remaining;
			cachedContext = context;
			digit = remaining == 0 ? null : COUNTDOWN.createGlyphVector(context, Integer.toString(remaining)).getOutline();
			ink = digit == null ? null : digit.getBounds();
			marker = null;
		}
		boolean below = ink != null && point.getY() - LABEL_GAP - ink.height < client.getViewportYOffset();
		if (!g.getTransform().isIdentity() || !AlphaComposite.SrcOver.equals(g.getComposite())
			|| g.getRenderingHint(RenderingHints.KEY_STROKE_CONTROL) != RenderingHints.VALUE_STROKE_DEFAULT)
		{
			paintMarker(g, point.getX(), point.getY(), below);
			return;
		}
		int extent = ink == null ? RING_MARGIN : LABEL_GAP + ink.height;
		int centreY = below ? RING_MARGIN : extent;
		if (marker == null || labelBelow != below)
		{
			labelBelow = below;
			marker = new BufferedImage(2 * RING_MARGIN, extent + RING_MARGIN, BufferedImage.TYPE_INT_ARGB_PRE);
			Graphics2D sprite = marker.createGraphics();
			try
			{
				sprite.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				paintMarker(sprite, RING_MARGIN, centreY, below);
			}
			finally
			{
				sprite.dispose();
			}
		}
		g.drawImage(marker, point.getX() - RING_MARGIN, point.getY() - centreY, null);
	}

	private void paintMarker(Graphics2D g, int x, int y, boolean below)
	{
		g.setStroke(BORDER);
		g.setColor(Color.BLACK);
		g.drawOval(x - 8, y - 8, 16, 16);
		g.setStroke(LINE);
		g.setColor(TfaUtilitiesConfig.DEFAULT_HIGHLIGHT_COLOR);
		g.drawOval(x - 8, y - 8, 16, 16);
		if (digit != null)
		{
			int top = below ? y + LABEL_GAP : y - LABEL_GAP - ink.height;
			g.translate(x - ink.x - ink.width / 2, top - ink.y);
			g.setColor(Color.WHITE);
			g.fill(digit);
		}
	}
}

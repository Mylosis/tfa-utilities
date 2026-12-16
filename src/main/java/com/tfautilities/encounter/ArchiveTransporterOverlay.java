package com.tfautilities.encounter;

import com.tfautilities.TfaUtilitiesConfig;
import com.tfautilities.TfaUtilitiesPlugin;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GroundObjectDespawned;
import net.runelite.api.events.GroundObjectSpawned;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;

@Singleton
public class ArchiveTransporterOverlay extends Overlay
{
	private static final int NEXUS = 16471;
	private static final Set<Integer> DESTINATIONS = Set.of(16214, 16215, 16216, 16726, 16727, 16728);
	private static final int SEARCH_RADIUS = 12;
	private static final int WEST_ARENA_X = 4069;
	private static final int EAST_ARENA_X = 4184;
	private static final BasicStroke OUTER_LINE = new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
	private static final BasicStroke LINE = new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

	private final Client client;
	private final TfaUtilitiesConfig config;
	private final OverlayManager overlays;
	private boolean inNexus;
	private boolean checkBeforeDraw;
	private LocalPoint arrival;
	private int room = -1;
	private TileObject target;
	private int targetX;
	private int targetY;

	@Inject
	ArchiveTransporterOverlay(TfaUtilitiesPlugin plugin, Client client, TfaUtilitiesConfig config, OverlayManager overlays)
	{
		super(plugin);
		this.client = client;
		this.config = config;
		this.overlays = overlays;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	public void startUp()
	{
		overlays.add(this);
	}

	public void shutDown()
	{
		overlays.remove(this);
		inNexus = false;
		clear();
	}

	private void clear()
	{
		checkBeforeDraw = false;
		room = -1;
		arrival = null;
		target = null;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			checkBeforeDraw = inNexus;
		}
		else
		{
			clear();
			if (event.getGameState() != GameState.LOADING)
			{
				inNexus = false;
			}
		}
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		objectChanged(event.getGameObject());
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		objectChanged(event.getGameObject());
	}

	@Subscribe
	public void onGroundObjectSpawned(GroundObjectSpawned event)
	{
		objectChanged(event.getGroundObject());
	}

	@Subscribe
	public void onGroundObjectDespawned(GroundObjectDespawned event)
	{
		objectChanged(event.getGroundObject());
	}

	private void objectChanged(TileObject object)
	{
		if ((inNexus || room != -1) && transporter(object))
		{
			target = null;
			checkBeforeDraw = true;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		refresh(false);
	}

	private void refresh(boolean firstDraw)
	{
		checkBeforeDraw = false;
		if (client.getGameState() == GameState.LOADING)
		{
			clear();
			return;
		}
		WorldView view = client.getTopLevelWorldView();
		Player player = client.getLocalPlayer();
		if (!config.archiveTransporter() || client.getGameState() != GameState.LOGGED_IN
			|| view == null || !view.isInstance() || view.getScene() == null
			|| client.getVarbitValue(VarbitID.TFA_CLIENT_SPECTATE_MODE) != 0
			|| player == null || player.getWorldView() != view || player.getLocalLocation() == null)
		{
			clear();
			if (!firstDraw) inNexus = false;
			return;
		}
		LocalPoint here = player.getLocalLocation();
		WorldPoint template = WorldPoint.fromLocalInstance(client, here);
		if (template == null)
		{
			clear();
			return;
		}
		int region = template.getRegionID();
		boolean onApproach = template.getX() > WEST_ARENA_X && template.getX() < EAST_ARENA_X;
		if (inNexus && region != NEXUS)
		{
			onApproach = onApproach && DESTINATIONS.contains(region);
			if (firstDraw && !onApproach) return;
			room = region;
			arrival = here;
		}
		inNexus = region == NEXUS;
		if (room != region || !onApproach)
		{
			clear();
			return;
		}
		Tile[][] tiles = view.getScene().getTiles()[view.getPlane()];
		if (!stillPresent(tiles))
		{
			target = find(tiles, arrival.getSceneX(), arrival.getSceneY());
		}
	}

	private boolean stillPresent(Tile[][] tiles)
	{
		if (target == null || targetX >= tiles.length || targetY >= tiles[targetX].length) return false;
		Tile tile = tiles[targetX][targetY];
		if (tile == null || !transporter(target)) return false;
		if (tile.getGroundObject() == target) return true;
		for (GameObject object : tile.getGameObjects())
		{
			if (object == target) return true;
		}
		return false;
	}

	private static boolean transporter(TileObject object)
	{
		if (object == null) return false;
		int id = object.getId();
		return id == ObjectID.TFA_BOSS_TELEPORTER || id == ObjectID.TFA_TELEPORTER_MOIA
			|| id == ObjectID.TFA_TELEPORTER_JELLY;
	}

	private TileObject find(Tile[][] tiles, int x, int y)
	{
		TileObject found = null;
		for (int i = Math.max(0, x - SEARCH_RADIUS); i <= x + SEARCH_RADIUS && i < tiles.length; i++)
		{
			for (int j = Math.max(0, y - SEARCH_RADIUS); j <= y + SEARCH_RADIUS && j < tiles[i].length; j++)
			{
				Tile tile = tiles[i][j];
				if (tile == null) continue;
				TileObject ground = tile.getGroundObject();
				if (transporter(ground))
				{
					if (found != null && found != ground) return null;
					found = ground;
					targetX = i;
					targetY = j;
				}
				for (GameObject object : tile.getGameObjects())
				{
					if (!transporter(object)) continue;
					if (found != null && found != object) return null;
					found = object;
					targetX = i;
					targetY = j;
				}
			}
		}
		return found;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (checkBeforeDraw)
		{
			refresh(true);
		}
		TileObject object = target;
		if (object == null || !config.archiveTransporter() || client.getGameState() != GameState.LOGGED_IN
			|| client.isMenuOpen()) return null;
		WorldView view = client.getTopLevelWorldView();
		if (view == null || object.getWorldView() != view || object.getPlane() != view.getPlane()) return null;
		Shape shape = object instanceof GameObject ? ((GameObject) object).getConvexHull() : object.getClickbox();
		Rectangle bounds = shape == null ? null : shape.getBounds();
		boolean fallback = bounds == null || bounds.isEmpty();
		if (fallback)
		{
			shape = object.getCanvasTilePoly();
			if (shape == null) return null;
			bounds = shape.getBounds();
		}
		if (!bounds.intersects(client.getViewportXOffset(), client.getViewportYOffset(),
			client.getViewportWidth(), client.getViewportHeight())) return null;
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.clipRect(client.getViewportXOffset(), client.getViewportYOffset(), client.getViewportWidth(), client.getViewportHeight());
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			Color color = config.archiveTransporterColor();
			g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 38));
			g.fill(shape);
			g.setStroke(OUTER_LINE);
			g.draw(shape);
			g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 193));
			g.setStroke(LINE);
			g.draw(shape);
		}
		finally
		{
			g.dispose();
		}
		return null;
	}
}

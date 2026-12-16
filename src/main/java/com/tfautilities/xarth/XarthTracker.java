package com.tfautilities.xarth;

import com.tfautilities.TfaUtilitiesConfig;
import com.tfautilities.TfaUtilitiesConfig.CorpseNumbering;
import com.tfautilities.TfaUtilitiesPlugin;
import com.tfautilities.encounter.EncounterTracker;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;

@Singleton
public class XarthTracker extends Overlay
{
	private static final int XARTH_REGION = 16726;
	private static final int MAX_INTRA_WAVE_GAP = 5;

	private static final class Label
	{
		final int firstInWave;
		final String continuous;
		final String position;

		Label(int number, int firstInWave)
		{
			this.firstInWave = firstInWave;
			continuous = Integer.toString(number);
			position = Integer.toString(number - firstInWave + 1);
		}
	}

	private final Client client;
	private final TfaUtilitiesConfig config;
	private final OverlayManager overlays;
	private final EncounterTracker encounters;
	private final Map<NPC, Label> labels = new IdentityHashMap<>();
	private boolean tracking;
	private int observed;
	private int waveStart;
	private int lastSpawnTick;
	private int spawnedThisTick;
	private NPC pending;
	private Font numberFont;

	@Inject
	XarthTracker(TfaUtilitiesPlugin plugin, Client client, TfaUtilitiesConfig config, OverlayManager overlays,
		EncounterTracker encounters)
	{
		super(plugin);
		this.client = client;
		this.config = config;
		this.overlays = overlays;
		this.encounters = encounters;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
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
		tracking = false;
		observed = spawnedThisTick = 0;
		waveStart = lastSpawnTick = 0;
		pending = null;
		labels.clear();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN)
		{
			reset();
		}
	}

	private boolean inRoom()
	{
		WorldView view = client.getTopLevelWorldView();
		Player me = client.getLocalPlayer();
		if (view == null || !view.isInstance() || me == null || client.getGameState() != GameState.LOGGED_IN)
		{
			return false;
		}
		WorldPoint tile = WorldPoint.fromLocalInstance(client, me.getLocalLocation());
		return tile != null && tile.getRegionID() == XARTH_REGION;
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!config.corpseNumbers() || !inRoom())
		{
			if (tracking)
			{
				reset();
			}
			return;
		}
		tracking = true;
		if (spawnedThisTick == 0) return;
		int tick = client.getTickCount();
		if (waveStart == 0 || tick - lastSpawnTick > MAX_INTRA_WAVE_GAP)
		{
			waveStart = observed - spawnedThisTick + 1;
		}
		lastSpawnTick = tick;
		if (spawnedThisTick == 1 && pending != null)
		{
			labels.put(pending, new Label(observed, waveStart));
		}
		pending = null;
		spawnedThisTick = 0;
	}

	private static boolean corpse(NPC npc)
	{
		return npc.getId() == NpcID.TFA_XARTH_CORPSE || npc.getId() == NpcID.TFA_XARTH_CORPSE_DOUSED;
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		NPC npc = event.getNpc();
		if (!tracking || npc.getWorldView() != client.getTopLevelWorldView())
		{
			return;
		}
		if (!corpse(npc) || npc == pending || labels.containsKey(npc))
		{
			return;
		}
		labels.keySet().removeIf(old -> old.getIndex() == npc.getIndex());
		pending = npc;
		++observed;
		++spawnedThisTick;
	}

	@Subscribe
	public void onNpcChanged(NpcChanged event)
	{
		if (tracking && !corpse(event.getNpc()))
		{
			remove(event.getNpc());
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (tracking && event.getActor() instanceof NPC)
		{
			remove((NPC) event.getActor());
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		if (tracking)
		{
			remove(event.getNpc());
		}
	}

	private void remove(NPC npc)
	{
		if (npc == pending)
		{
			pending = null;
		}
		labels.remove(npc);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (labels.isEmpty())
		{
			return null;
		}
		int size = Math.max(8, Math.min(64, config.corpseTextSize()));
		if (numberFont == null || numberFont.getSize() != size)
		{
			numberFont = FontManager.getRunescapeBoldFont().deriveFont((float) size);
		}
		Font original = graphics.getFont();
		Color originalColor = graphics.getColor();
		try
		{
			graphics.setFont(numberFont);
			renderLabels(graphics);
		}
		finally
		{
			graphics.setFont(original);
			graphics.setColor(originalColor);
		}
		return null;
	}

	private void renderLabels(Graphics2D graphics)
	{
		boolean perWave = config.corpseNumbering() == CorpseNumbering.PER_WAVE;
		Color current = config.corpseCurrentColor();
		Color previous = config.corpsePreviousColor();
		for (Map.Entry<NPC, Label> entry : labels.entrySet())
		{
			NPC npc = entry.getKey();
			if (npc.isDead() || !corpse(npc) || encounters.hiddenEarly(npc))
			{
				continue;
			}
			Label order = entry.getValue();
			String label = perWave ? order.position : order.continuous;
			Point location = npc.getCanvasTextLocation(graphics, label, npc.getLogicalHeight() + 30);
			if (location != null)
			{
				drawNumber(graphics, location, label, order.firstInWave == waveStart ? current : previous);
			}
		}
	}

	private void drawNumber(Graphics2D graphics, Point location, String label, Color color)
	{
		int x = location.getX();
		int y = location.getY();
		int width = Math.max(1, Math.round(numberFont.getSize() / 16f));
		graphics.setColor(Color.BLACK);
		graphics.drawString(label, x - width, y);
		graphics.drawString(label, x + width, y);
		graphics.drawString(label, x, y - width);
		graphics.drawString(label, x, y + width);
		if (width > 1)
		{
			graphics.drawString(label, x - width, y - width);
			graphics.drawString(label, x - width, y + width);
			graphics.drawString(label, x + width, y - width);
			graphics.drawString(label, x + width, y + width);
		}
		graphics.setColor(color);
		graphics.drawString(label, x, y);
	}
}

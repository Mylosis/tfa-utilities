package com.tfautilities.ocellus;

import com.tfautilities.TfaUtilitiesConfig;
import com.tfautilities.TfaUtilitiesPlugin;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

@Singleton
class OcellusMetronome extends Overlay
{
	private static final int XARTH_BAR_CLEARANCE = 14;
	private final Client client;
	private final TfaUtilitiesConfig config;
	private final ConfigManager settings;
	private final OverlayManager overlays;
	private final LocalRevival revival = new LocalRevival();
	private long ticks;
	private String number;
	private boolean showPlayer;
	private NPC target;
	private MetronomeBoss targetBoss;
	private Font font;

	@Inject
	OcellusMetronome(TfaUtilitiesPlugin plugin, Client client, TfaUtilitiesConfig config,
		ConfigManager settings, OverlayManager overlays)
	{
		super(plugin);
		this.client = client;
		this.config = config;
		this.settings = settings;
		this.overlays = overlays;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.UNDER_WIDGETS);
		setPriority(PRIORITY_MED);
	}

	void tick(NPC selectedBoss, boolean playerRequested, Player player, boolean inBossRoom)
	{
		ticks++;
		clearDisplay();
		if (!inBossRoom && !playerRequested)
		{
			revival.reset();
			return;
		}
		if (!revival.alive(client, player, inBossRoom)) return;
		showPlayer = playerRequested && !otherCounterVisible();
		if (selectedBoss != null && !selectedBoss.isDead())
		{
			target = selectedBoss;
			targetBoss = MetronomeBoss.fromNpc(target.getId());
		}
		if (!showPlayer && target == null) return;
		int cycle = Math.max(2, Math.min(10, config.ocellusBeats()));
		number = Long.toString(1 + (ticks - 1) % cycle);
	}

	private boolean otherCounterVisible()
	{
		return Boolean.parseBoolean(settings.getConfiguration("visualmetronome", "showPlayerTick"))
			&& overlays.anyMatch(overlay -> "VisualMetronomeNumberOverlay".equals(overlay.getName()));
	}

	private void clearDisplay()
	{
		number = null;
		target = null;
		showPlayer = false;
	}

	void hidePlayer()
	{
		showPlayer = false;
	}

	void playerDied()
	{
		clearDisplay();
		revival.reset();
	}

	void leaveRoom()
	{
		clearDisplay();
	}

	void hide()
	{
		leaveRoom();
		revival.reset();
	}

	void stop()
	{
		hide();
		ticks = 0;
	}

	String number()
	{
		return showPlayer && config.ocellusMetronome() ? number : null;
	}

	NPC target()
	{
		return target != null && config.bossMetronome() && !target.isDead()
			&& MetronomeBoss.fromNpc(target.getId()) == targetBoss ? target : null;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (number == null) return null;
		Player player = client.getLocalPlayer();
		WorldView view = player == null ? null : player.getWorldView();
		if (view == null || (player.isDead() && !revival.revived()) || client.getTopLevelWorldView() == null)
		{
			return null;
		}
		NPC boss = target();
		if (number() != null) draw(graphics, player, view);
		if (boss != null && boss.getWorldView() == view) draw(graphics, boss, view);
		return null;
	}

	private void draw(Graphics2D graphics, Actor actor, WorldView view)
	{
		if (actor.getLocalLocation() == null) return;
		Point point = Perspective.localToCanvas(client, actor.getLocalLocation(), view.getPlane(),
			actor.getLogicalHeight() + 20);
		if (point == null) return;
		int size = Math.max(8, Math.min(64, config.ocellusBeatSize()));
		if (font == null || font.getSize() != size)
		{
			font = new Font("Rockwell", Font.PLAIN, size);
		}
		Font previousFont = graphics.getFont();
		Color previousColor = graphics.getColor();
		try
		{
			graphics.setFont(font);
			FontMetrics metrics = graphics.getFontMetrics();
			int width = metrics.stringWidth(number);
			int baseline = point.getY();
			if (actor == target && targetBoss == MetronomeBoss.XARTH)
			{
				baseline -= XARTH_BAR_CLEARANCE + metrics.getDescent();
			}
			Point left = new Point(point.getX() - width / 2, baseline);
			OverlayUtil.renderTextLocation(graphics, left, number, config.ocellusBeatColor());
		}
		finally
		{
			graphics.setFont(previousFont);
			graphics.setColor(previousColor);
		}
	}
}

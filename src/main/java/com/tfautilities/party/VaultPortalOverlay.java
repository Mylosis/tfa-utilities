package com.tfautilities.party;

import com.tfautilities.TfaUtilitiesPlugin;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Point;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class VaultPortalOverlay extends Overlay
{
	private static final Color BACKGROUND = new Color(18, 13, 26, 218);
	private static final Color WAIT = new Color(255, 187, 75);
	private static final Color READY = new Color(126, 245, 139);
	private final Client client;
	private NPC portal;
	private PartyOrder.Notice notice;

	@Inject
	VaultPortalOverlay(TfaUtilitiesPlugin plugin, Client client)
	{
		super(plugin);
		this.client = client;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	void show(NPC portal, PartyOrder.Notice notice)
	{
		this.portal = portal;
		this.notice = notice;
	}

	void clear()
	{
		portal = null;
		notice = null;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		NPC exit = portal;
		PartyOrder.Notice shown = notice;
		if (exit == null || shown == null || exit.getId() != NpcID.TFA_VAULT_EXIT_SMALL)
		{
			return null;
		}
		Point anchor = exit.getCanvasTextLocation(graphics, "", exit.getLogicalHeight() + 12);
		if (anchor == null)
		{
			return null;
		}
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setFont(FontManager.getRunescapeBoldFont());
			FontMetrics font = g.getFontMetrics();
			int heading = font.stringWidth(shown.heading);
			int detail = font.stringWidth(shown.detail);
			int width = Math.max(heading, detail) + 16;
			int height = font.getHeight() * 2 + 8;
			int x = anchor.getX() - width / 2;
			int y = anchor.getY() - height - 6;
			Widget chat = client.getWidget(InterfaceID.Chatbox.CHATAREA);
			if (chat != null && !chat.isHidden())
			{
				Rectangle bounds = chat.getBounds();
				if (bounds.intersects(x, y, width, height + 6))
				{
					y = bounds.y - height - 6 - 2;
				}
			}
			if (!g.hitClip(x, y, width, height))
			{
				return null;
			}
			g.setColor(BACKGROUND);
			g.fillRoundRect(x, y, width, height, 8, 8);
			g.setColor(Color.WHITE);
			int baseline = y + 4 + font.getAscent();
			g.drawString(shown.heading, anchor.getX() - heading / 2, baseline);
			g.setColor(shown.next ? READY : WAIT);
			g.drawString(shown.detail, anchor.getX() - detail / 2, baseline + font.getHeight());
			int cx = anchor.getX();
			int base = y + height;
			g.fillPolygon(new int[]{cx - 6, cx + 6, cx}, new int[]{base, base, base + 6}, 3);
			return new Dimension(width, height + 6);
		}
		finally
		{
			g.dispose();
		}
	}
}

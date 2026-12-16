package com.tfautilities.party;

import com.tfautilities.TfaUtilitiesPlugin;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.annotation.Nullable;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.TitleComponent;

final class TfaPartyOverlay extends OverlayPanel
{
	@Nullable
	private volatile PartyOrder.Notice notice;

	@Inject
	TfaPartyOverlay(TfaUtilitiesPlugin plugin)
	{
		super(plugin);
		setPosition(OverlayPosition.TOP_LEFT);
		panelComponent.setPreferredSize(new Dimension(175, 0));
	}

	void show(@Nullable PartyOrder.Notice notice)
	{
		this.notice = notice;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		PartyOrder.Notice shown = notice;
		if (shown == null)
		{
			return null;
		}
		panelComponent.getChildren().add(TitleComponent.builder().text(shown.heading).build());
		panelComponent.getChildren().add(TitleComponent.builder().text(shown.detail)
			.color(shown.next ? Color.GREEN : Color.ORANGE).build());
		return super.render(graphics);
	}
}

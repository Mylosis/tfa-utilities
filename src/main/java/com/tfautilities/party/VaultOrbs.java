package com.tfautilities.party;

import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.TfaHud;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;

final class VaultOrbs
{
	private static final int GRID_WIDTH = 69;
	private final Client client;
	private final ClientThread clientThread;
	private Widget expanded;
	private int gridHeight;
	private int contentHeight;
	private int spectatorY;

	@Inject
	VaultOrbs(Client client, ClientThread clientThread)
	{
		this.client = client;
		this.clientThread = clientThread;
	}

	void shutDown()
	{
		clientThread.invoke(this::restore);
	}

	void update(boolean enabled)
	{
		if (!enabled || client.getVarbitValue(VarbitID.TFA_CLIENT_SPECTATE_MODE) != 0)
		{
			restore();
			return;
		}
		if (client.getVarbitValue(VarbitID.TFA_CLIENT_HIDEPLAYERS) != 1)
		{
			expanded = null;
			return;
		}
		Widget names = client.getWidget(TfaHud.CONTENT_NAMES);
		if (names != expanded)
		{
			expanded = null;
		}
		if (names == null || !names.isSelfHidden() || names.getOriginalWidth() != 0 || names.getOriginalHeight() != 0)
		{
			return;
		}
		Widget content = client.getWidget(TfaHud.CONTENT);
		Widget spectators = client.getWidget(TfaHud.CONTENT_SPECTATORS);
		if (content == null || spectators == null)
		{
			return;
		}

		int height = 0;
		for (Widget slot : names.getStaticChildren())
		{
			if (!slot.isSelfHidden())
			{
				height = Math.max(height, slot.getOriginalY() + slot.getOriginalHeight());
			}
		}
		if (height == 0)
		{
			return;
		}
		expanded = names;
		gridHeight = height;
		contentHeight = content.getOriginalHeight();
		spectatorY = spectators.isSelfHidden() ? -1 : spectators.getOriginalY();
		names.setOriginalWidth(GRID_WIDTH);
		names.setOriginalHeight(height);
		names.setHidden(false);
		content.setOriginalHeight(contentHeight + height);
		if (spectatorY >= 0)
		{
			spectators.setOriginalY(spectatorY + height);
		}
		content.revalidateScroll();
	}

	private void restore()
	{
		Widget names = expanded;
		expanded = null;
		if (names == null || names != client.getWidget(TfaHud.CONTENT_NAMES)
			|| client.getVarbitValue(VarbitID.TFA_CLIENT_HIDEPLAYERS) != 1
			|| names.getOriginalWidth() != GRID_WIDTH || names.getOriginalHeight() != gridHeight)
		{
			return;
		}
		Widget content = client.getWidget(TfaHud.CONTENT);
		Widget spectators = client.getWidget(TfaHud.CONTENT_SPECTATORS);
		if (content == null || spectators == null || content.getOriginalHeight() != contentHeight + gridHeight)
		{
			return;
		}
		names.setHidden(true);
		names.setOriginalWidth(0);
		names.setOriginalHeight(0);
		content.setOriginalHeight(contentHeight);
		if (spectatorY >= 0 && spectators.getOriginalY() == spectatorY + gridHeight)
		{
			spectators.setOriginalY(spectatorY);
		}
		content.revalidateScroll();
	}
}

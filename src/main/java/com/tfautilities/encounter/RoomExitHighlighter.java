package com.tfautilities.encounter;

import com.tfautilities.TfaUtilitiesConfig;
import java.util.function.Function;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.game.npcoverlay.HighlightedNpc;
import net.runelite.client.game.npcoverlay.NpcOverlayService;

@Singleton
public class RoomExitHighlighter implements Function<NPC, HighlightedNpc>
{
	private final Client client;
	private final ClientThread clientThread;
	private final TfaUtilitiesConfig config;
	private final NpcOverlayService overlays;
	private volatile boolean running;
	private boolean registered;

	@Inject
	RoomExitHighlighter(Client client, ClientThread clientThread, TfaUtilitiesConfig config, NpcOverlayService overlays)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.config = config;
		this.overlays = overlays;
	}

	public void startUp()
	{
		running = true;
		clientThread.invoke(this::refresh);
	}

	public void shutDown()
	{
		running = false;
		clientThread.invoke(this::refresh);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (TfaUtilitiesConfig.GROUP.equals(event.getGroup())
			&& (event.getKey() == null || "roomExitHighlight".equals(event.getKey())))
		{
			clientThread.invoke(this::refresh);
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		clientThread.invoke(this::refresh);
	}

	private void refresh()
	{
		boolean enabled = running && config.roomExitHighlight();
		if (enabled == registered)
		{
			return;
		}
		if (enabled)
		{
			overlays.registerHighlighter(this);
		}
		else
		{
			overlays.unregisterHighlighter(this);
		}
		registered = enabled;
	}

	@Override
	public HighlightedNpc apply(NPC npc)
	{
		int id = npc.getId();
		if (id != NpcID.TFA_ROOM_NAVIGATOR && id != NpcID.TFA_BLADE_NPC_VAULT_ENTRY)
		{
			return null;
		}
		return HighlightedNpc.builder()
			.npc(npc)
			.highlightColor(TfaUtilitiesConfig.DEFAULT_HIGHLIGHT_COLOR)
			.outline(true)
			.borderWidth(3f)
			.outlineFeather(1)
			.render(this::visible)
			.build();
	}

	private boolean visible(NPC npc)
	{
		WorldView view = client.getTopLevelWorldView();
		return running && client.getGameState() == GameState.LOGGED_IN
			&& view != null && view.isInstance() && npc.getWorldView() == view && !npc.isDead()
			&& client.getVarbitValue(VarbitID.TFA_CLIENT_SPECTATE_MODE) == 0;
	}
}

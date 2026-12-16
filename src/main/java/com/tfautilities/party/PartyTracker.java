package com.tfautilities.party;

import com.tfautilities.TfaUtilitiesConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.ui.overlay.OverlayManager;

@Singleton
public class PartyTracker
{
	private static final int OCELLUS = 16472;
	private static final int VAULT = 16474;
	private static final int LOBBY = 16470;

	private final PartyOrder order = new PartyOrder();
	private final Set<String> seenInVault = new HashSet<>();
	private final Client client;
	private final TfaUtilitiesConfig config;
	private final TfaPartyOverlay overlay;
	private final VaultPortalOverlay vault;
	private final VaultOrbs orbs;
	private boolean inVault;
	private final OverlayManager overlays;
	private ExitOrder waitingMode = ExitOrder.OFF;
	private PartyOrder.Notice lastWait;
	private int unsettledTicks;

	@Inject
	PartyTracker(Client client, TfaUtilitiesConfig config, TfaPartyOverlay overlay, VaultPortalOverlay vault,
		OverlayManager overlays, VaultOrbs orbs)
	{
		this.client = client;
		this.config = config;
		this.overlay = overlay;
		this.vault = vault;
		this.orbs = orbs;
		this.overlays = overlays;
	}

	public void startUp()
	{
		overlays.add(overlay);
		overlays.add(vault);
	}

	public void shutDown()
	{
		overlays.remove(overlay);
		overlays.remove(vault);
		inVault = false;
		orbs.shutDown();
		reset();
	}

	private void reset()
	{
		order.reset();
		hideNotices();
	}

	private void hideNotices()
	{
		seenInVault.clear();
		order.clearVault();
		overlay.show(null);
		vault.clear();
		waitingMode = ExitOrder.OFF;
		lastWait = null;
		unsettledTicks = 0;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		inVault = false;
		switch (event.getGameState())
		{
			case HOPPING:
			case LOGIN_SCREEN:
			case LOGGING_IN:
			case CONNECTION_LOST:
				reset();
				break;
			case LOADING:
				hideNotices();
				break;
		}
	}

	@Subscribe
	public void onBeforeRender(BeforeRender event)
	{
		orbs.update(inVault && config.vaultPartyOrbs());
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		inVault = false;
		if (client.getGameState() != GameState.LOGGED_IN || client.getTopLevelWorldView() == null)
		{
			hideNotices();
			return;
		}
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			hideNotices();
			return;
		}
		boolean instance = client.getTopLevelWorldView().isInstance();
		if (!instance && !order.tracking())
		{
			reset();
			return;
		}
		WorldPoint position = instance ? WorldPoint.fromLocalInstance(client, player.getLocalLocation()) : player.getWorldLocation();
		if (position == null)
		{
			hideNotices();
			return;
		}
		int region = position.getRegionID();
		inVault = instance && region == VAULT;
		String me = PartyOrder.name(player.getName());
		if (inVault && order.tracking())
		{
			showVault(me);
			return;
		}
		hideNotices();
		if (instance && region == OCELLUS)
		{
			order.atOcellus(client.getVarpValue(VarPlayerID.TOTAL_COMPLETED_THEFRACTUREDARCHIVE), me, members(client, me));
		}
		else if (!instance && region == LOBBY && order.tracking() && config.lobbyWarnings())
		{
			Widget names = client.getWidget(InterfaceID.TfaLobby.NAMES);
			List<String> current = names == null || names.isHidden() || client.getVarbitValue(VarbitID.TFA_CLIENT_PARTYSTATUS) == 0
				? List.of() : PartyOrder.lobbyNames(names.getText());
			overlay.show(order.lobby(me, current));
		}
		else
		{
			reset();
		}
	}

	private void showVault(String me)
	{
		overlay.show(null);
		vault.clear();
		ExitOrder mode = config.exitOrder();
		Set<String> outside = new HashSet<>();
		List<String> roster = members(client, me, outside);
		Set<String> missing = new HashSet<>(seenInVault);
		for (Player player : client.getTopLevelWorldView().players())
		{
			String name = PartyOrder.name(player.getName());
			missing.remove(name);
			if (!outside.contains(name) && roster.contains(name))
			{
				seenInVault.add(name);
			}
		}
		outside.retainAll(missing);
		PartyOrder.Notice notice = order.vault(me, roster, mode, outside, missing);
		if (notice == null && lastWait != null && waitingMode == mode && unsettledTicks < 2)
		{
			unsettledTicks++;
			notice = lastWait;
		}
		else
		{
			unsettledTicks = 0;
			lastWait = notice != null && !notice.next ? notice : null;
			waitingMode = lastWait == null ? ExitOrder.OFF : mode;
		}
		if (notice == null)
		{
			return;
		}
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (npc.getId() == NpcID.TFA_VAULT_EXIT_SMALL)
			{
				vault.show(npc, notice);
				break;
			}
		}
	}

	static List<String> members(Client client, String me)
	{
		return members(client, me, null);
	}

	private static List<String> members(Client client, String me, Set<String> outside)
	{
		List<String> roster = new ArrayList<>(8);
		for (int i = 0; i < 8; ++i)
		{
			int state = client.getVarbitValue(VarbitID.TFA_CLIENT_P0 + i);
			if (state == 0)
			{
				continue;
			}
			String name = PartyOrder.name(client.getVarcStrValue(VarClientID.TFA_CLIENT_NAME0 + i));
			if (name.isEmpty() || name.equalsIgnoreCase("null") || name.equals("-") || roster.contains(name))
			{
				return List.of();
			}
			roster.add(name);
			if (outside != null && state == 31)
			{
				outside.add(name);
			}
		}
		return roster.contains(me) ? roster : List.of();
	}
}

package com.tfautilities;

import com.google.inject.Provides;
import com.tfautilities.TfaUtilitiesConfig.Quantity;
import com.tfautilities.encounter.ArchiveTransporterOverlay;
import com.tfautilities.encounter.EarlyDeathTracker;
import com.tfautilities.encounter.EncounterTracker;
import com.tfautilities.encounter.RoomExitHighlighter;
import com.tfautilities.encounter.RoomExitPreview;
import com.tfautilities.mvp.MvpTracker;
import com.tfautilities.ocellus.OcellusTracker;
import com.tfautilities.party.PartyTracker;
import com.tfautilities.xarth.XarthTracker;
import java.util.function.Function;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.KeyCode;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID.OmnishopMain;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Text;

@PluginDescriptor(
	name = "TFA Utilities",
	internalName = "tfa-utilities",
	description = "Quick-buy, hide dead NPCs, quadrant helper & much more.",
	tags = {"tfa", "tfaq", "qol", "util", "utilities", "fractured archive", "quartermaster", "resupply", "raid", "mvp", "party"}
)
public class TfaUtilitiesPlugin extends Plugin
{
	private enum Supply
	{
		BREW("Saradomin brew(4)", "brew", TfaUtilitiesConfig::brew),
		RESTORE("Super restore(4)", "restore", c -> c.restore().quantity()),
		PRAYER("Prayer potion(4)", "prayer", c -> c.prayer().quantity()),
		MANTA("Manta ray", "manta", TfaUtilitiesConfig::manta),
		HALIBUT("Halibut", "halibut", TfaUtilitiesConfig::halibut),
		KRILL("Giant krill", "krill", TfaUtilitiesConfig::krill);

		final String name;
		final String key;
		final Function<TfaUtilitiesConfig, Quantity> preference;

		Supply(String name, String key, Function<TfaUtilitiesConfig, Quantity> preference)
		{
			this.name = name;
			this.key = key;
			this.preference = preference;
		}
	}

	@Inject
	private Client client;
	@Inject
	private ConfigManager configManager;
	@Inject
	private TfaUtilitiesConfig config;
	@Inject
	private EventBus events;
	@Inject
	private PartyTracker party;
	@Inject
	private EncounterTracker encounters;
	@Inject
	private EarlyDeathTracker predictions;
	@Inject
	private MvpTracker mvp;
	@Inject
	private XarthTracker xarth;
	@Inject
	private OcellusTracker ocellus;
	@Inject
	private ArchiveTransporterOverlay transporter;
	@Inject
	private RoomExitHighlighter roomExits;
	@Inject
	private RoomExitPreview exitPreview;

	@Override
	protected void startUp()
	{
		mvp.startUp(this::getPluginDirectory);
		party.startUp();
		encounters.startUp();
		xarth.startUp();
		ocellus.startUp();
		transporter.startUp();
		roomExits.startUp();
		exitPreview.startUp();
		events.register(mvp);
		events.register(party);
		events.register(encounters);
		events.register(predictions);
		events.register(xarth);
		events.register(ocellus);
		events.register(transporter);
		events.register(roomExits);
		events.register(exitPreview);
	}

	@Override
	protected void shutDown()
	{
		events.unregister(exitPreview);
		events.unregister(roomExits);
		events.unregister(transporter);
		events.unregister(ocellus);
		events.unregister(xarth);
		events.unregister(predictions);
		events.unregister(encounters);
		events.unregister(party);
		events.unregister(mvp);
		exitPreview.shutDown();
		roomExits.shutDown();
		transporter.shutDown();
		ocellus.shutDown();
		xarth.shutDown();
		encounters.shutDown();
		party.shutDown();
		mvp.shutDown();
	}

	@Provides
	TfaUtilitiesConfig provideConfig(ConfigManager manager)
	{
		return manager.getConfig(TfaUtilitiesConfig.class);
	}

	private boolean inShop()
	{
		Widget frame = client.getWidget(OmnishopMain.FRAME);
		Widget title = frame == null ? null : frame.getChild(1);
		return title != null && !title.isHidden() && "Alliance Supplies".equals(title.getText());
	}

	private static boolean isListAction(MenuEntry entry)
	{
		return entry.getParam1() == OmnishopMain.LIST
			&& (entry.getType() == MenuAction.CC_OP || entry.getType() == MenuAction.CC_OP_LOW_PRIORITY);
	}

	private static Supply supplyFor(MenuEntry entry)
	{
		if (!isListAction(entry))
		{
			return null;
		}
		String target = Text.removeTags(entry.getTarget());
		for (Supply supply : Supply.values())
		{
			if (supply.name.equals(target))
			{
				return supply;
			}
		}
		return null;
	}

	private static int findBuy(MenuEntry[] entries, MenuEntry row, Quantity quantity)
	{
		String target = Text.removeTags(row.getTarget());
		for (int i = entries.length - 1; i >= 0; --i)
		{
			MenuEntry entry = entries[i];
			if (!isListAction(entry) || entry.getParam0() != row.getParam0()
				|| !target.equals(Text.removeTags(entry.getTarget())))
			{
				continue;
			}
			String option = Text.removeTags(entry.getOption());
			if (quantity.toString().equals(option) || (quantity == Quantity.ONE && "Buy".equals(option)))
			{
				return i;
			}
		}
		return -1;
	}

	@Subscribe(priority = -2)
	public void onPostMenuSort(PostMenuSort event)
	{
		if (client.isMenuOpen() || !inShop() || client.isKeyPressed(KeyCode.KC_SHIFT))
		{
			return;
		}
		applyQuickBuy();
	}

	private void applyQuickBuy()
	{
		Menu menu = client.getMenu();
		MenuEntry[] entries = menu.getMenuEntries();
		int top = entries.length - 1;
		Supply supply = top < 0 ? null : supplyFor(entries[top]);
		if (supply == null)
		{
			return;
		}
		Quantity preferred = supply.preference.apply(config);
		if (preferred == Quantity.DEFAULT)
		{
			return;
		}
		int index = findBuy(entries, entries[top], preferred);
		if (index < 0)
		{
			index = findBuy(entries, entries[top], Quantity.ONE);
		}
		if (index >= 0 && index != top)
		{
			MenuEntry buy = entries[index];
			System.arraycopy(entries, index + 1, entries, index, top - index);
			entries[top] = buy;
			menu.setMenuEntries(entries);
		}
	}

	@Subscribe(priority = -2)
	public void onMenuOpened(MenuOpened event)
	{
		if (!inShop())
		{
			return;
		}
		if (!client.isKeyPressed(KeyCode.KC_SHIFT))
		{
			applyQuickBuy();
			return;
		}
		MenuEntry row = event.getFirstEntry();
		Supply supply = row == null ? null : supplyFor(row);
		if (supply == null)
		{
			return;
		}
		Quantity current = supply.preference.apply(config);
		Menu submenu = client.getMenu().createMenuEntry(1)
			.setOption("Set quick-buy")
			.setTarget(row.getTarget())
			.setType(MenuAction.RUNELITE)
			.createSubMenu();
		for (Quantity quantity : Quantity.values())
		{
			if (quantity != Quantity.DEFAULT && findBuy(event.getMenuEntries(), row, quantity) >= 0)
			{
				submenu.createMenuEntry(0)
					.setOption(quantity + (quantity == current ? " (current)" : ""))
					.setType(MenuAction.RUNELITE)
					.onClick(e -> configManager.setConfiguration(TfaUtilitiesConfig.GROUP, supply.key, quantity.name()));
			}
		}
		submenu.createMenuEntry(0)
			.setOption("Reset to default")
			.setType(MenuAction.RUNELITE)
			.onClick(e -> configManager.unsetConfiguration(TfaUtilitiesConfig.GROUP, supply.key));
	}
}

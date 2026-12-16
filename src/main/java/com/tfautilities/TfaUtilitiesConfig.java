package com.tfautilities;

import com.tfautilities.ocellus.Censer;
import com.tfautilities.ocellus.MetronomeBoss;
import com.tfautilities.ocellus.QuadrantStyle;
import com.tfautilities.party.ExitOrder;
import java.awt.Color;
import java.util.Set;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(TfaUtilitiesConfig.GROUP)
public interface TfaUtilitiesConfig extends Config
{
	String GROUP = "tfautilities";
	Color DEFAULT_HIGHLIGHT_COLOR = new Color(0x368D2B);

	@ConfigSection(name = "Reward Room", description = "Party orbs, vault exit order and party changes back in the lobby", position = 5)
	String PARTY = "party";

	@ConfigItem(keyName = "vaultPartyOrbs", name = "Vault Party Orbs", section = PARTY, position = 0,
		description = "Show the raid's party orbs in the reward room as teammates leave")
	default boolean vaultPartyOrbs()
	{
		return true;
	}

	@ConfigItem(keyName = "lobbyWarnings", name = "Lobby Party Changes", section = PARTY, position = 1,
		description = "Warn if someone is missing or the party order changes after a clear")
	default boolean lobbyWarnings()
	{
		return false;
	}

	@ConfigItem(keyName = "exitOrder", name = "Vault Exit Warning", section = PARTY, position = 2,
		description = "Show your turn above the portal. Wait for everyone ahead or just the original leader")
	default ExitOrder exitOrder()
	{
		return ExitOrder.OFF;
	}

	@ConfigSection(name = "MVP Board", description = "Open the board before anyone leaves the vault", position = 6)
	String MVP = "mvpBoard";

	@ConfigItem(keyName = "mvpSummary", name = "Show MVP Summary in Chat", section = MVP, position = 0,
		description = "Show the MVP and your stats on the first full board. Use ::tfamvp for everyone")
	default boolean mvpSummary()
	{
		return false;
	}

	@ConfigItem(keyName = "exportMvpBoards", name = "Save MVP Boards Locally", section = MVP, position = 1,
		description = "Save each complete board as a local JSON file with player names and stats")
	default boolean exportMvpBoards()
	{
		return false;
	}

	@ConfigSection(name = "Hide Dead NPCs", description = "A wrong kill prediction can hide a living enemy for up to four ticks", position = 4)
	String DEATHS = "hideDead";

	@ConfigItem(keyName = "hideDeadKeepOverheads", name = "Show Hitsplats and HP Bar", section = DEATHS, position = 0,
		description = "Keep hitsplats and health bars when hiding enemies")
	default boolean hideDeadKeepOverheads()
	{
		return false;
	}

	@ConfigItem(keyName = "hideDeadJellies", name = "Dreadnoth Mini Jellies", section = DEATHS, position = 1,
		description = "Hide on death or when your XP drop suggests a kill")
	default boolean hideDeadJellies()
	{
		return true;
	}

	@ConfigItem(keyName = "hideDeadCorpses", name = "Xarth Corpses", section = DEATHS, position = 2,
		description = "Hide on death or when your XP drop suggests a kill. Includes doused corpses")
	default boolean hideDeadCorpses()
	{
		return true;
	}

	@ConfigItem(keyName = "hideDeadBinders", name = "Moia Undead Binders", section = DEATHS, position = 3,
		description = "Hide on death or when your XP drop suggests a kill")
	default boolean hideDeadBinders()
	{
		return true;
	}

	@ConfigItem(keyName = "hideDeadImps", name = "Dagon'hai Imps", section = DEATHS, position = 4,
		description = "Hide only on confirmed death. Rifts, monks and the elder stay visible")
	default boolean hideDeadImps()
	{
		return true;
	}

	@ConfigSection(name = "General", description = "Highlight room entrances and exits", position = 0)
	String GENERAL = "general";

	@ConfigItem(keyName = "archiveTransporter", name = "Highlight Transporter", section = GENERAL, position = 0,
		description = "Outline the transporter from arrival in a side room until you enter the arena")
	default boolean archiveTransporter()
	{
		return true;
	}

	@ConfigItem(keyName = "archiveTransporterColor", name = "    Transporter Color", section = GENERAL, position = 1,
		description = "Choose the outline, glow and fill color for Highlight Transporter")
	default Color archiveTransporterColor()
	{
		return DEFAULT_HIGHLIGHT_COLOR;
	}

	@ConfigItem(keyName = "roomExitHighlight", name = "Highlight Exit NPC", section = GENERAL, position = 2,
		description = "Outline the exit NPC when it appears. This is the Alliance Navigator after a side room or The Blade after Ocellus.")
	default boolean roomExitHighlight()
	{
		return true;
	}

	@ConfigItem(keyName = "roomExitPreview", name = "Predict NPC Location", section = GENERAL, position = 3,
		description = "Predict the exit NPC spawn with a ring in Bork, Moia, Xarth and Ocellus. The number above it counts down game ticks when timing is known.")
	default boolean roomExitPreview()
	{
		return true;
	}

	@ConfigSection(name = "Encounter Overlays", description = "Corpse numbers at Xarth and a quadrant marker at Ocellus", position = 2)
	String OVERLAYS = "encounterOverlays";

	@ConfigItem(keyName = "corpseNumbers", name = "Xarth Corpse Order", section = OVERLAYS, position = 0,
		description = "Number corpses in spawn order")
	default boolean corpseNumbers()
	{
		return true;
	}

	enum CorpseNumbering
	{
		PER_WAVE("Per wave"), CONTINUOUS("Continuous");

		private final String label;

		CorpseNumbering(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(keyName = "corpseNumbering", name = "    Numbering", section = OVERLAYS, position = 1,
		description = "Restart Xarth Corpse Order at 1 each wave or keep counting")
	default CorpseNumbering corpseNumbering()
	{
		return CorpseNumbering.PER_WAVE;
	}

	@Range(min = 8, max = 64)
	@Units(Units.PIXELS)
	@ConfigItem(keyName = "corpseTextSize", name = "    Text Size", section = OVERLAYS, position = 2,
		description = "Xarth Corpse Order looks sharpest at multiples of 16")
	default int corpseTextSize()
	{
		return 16;
	}

	@ConfigItem(keyName = "corpseCurrentColor", name = "    Current Wave Color", section = OVERLAYS, position = 3,
		description = "Xarth Corpse Order numbers for the newest wave")
	default Color corpseCurrentColor()
	{
		return Color.WHITE;
	}

	@ConfigItem(keyName = "corpsePreviousColor", name = "    Older Wave Color", section = OVERLAYS, position = 4,
		description = "Xarth Corpse Order numbers for all earlier waves")
	default Color corpsePreviousColor()
	{
		return new Color(0x92B9DF);
	}

	@ConfigItem(keyName = "ocellusTransition", name = "Ocellus Transition", section = OVERLAYS, position = 5,
		description = "Mark the quadrant opposite your target censer until P2 begins")
	default boolean ocellusTransition()
	{
		return true;
	}

	@ConfigItem(keyName = "ocellusCenser", name = "    Target Censer", section = OVERLAYS, position = 6,
		description = "Pick where you want to end up. Ocellus Transition marks the opposite quadrant")
	default Censer ocellusCenser()
	{
		return Censer.BANDOS;
	}

	@Range(min = 0, max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "ocellusMarkerHealth", name = "    P1 HP Threshold", section = OVERLAYS, position = 7,
		description = "Start Ocellus Transition at this much health. 0% waits for the transformation")
	default int ocellusMarkerHealth()
	{
		return 5;
	}

	@ConfigItem(keyName = "ocellusMarkerStyle", name = "    Quadrant Style", section = OVERLAYS, position = 8,
		description = "How Ocellus Transition marks the quadrant")
	default QuadrantStyle ocellusMarkerStyle()
	{
		return QuadrantStyle.OUTLINE_ONLY;
	}

	@ConfigItem(keyName = "ocellusMarkerColor", name = "    Quadrant Color", section = OVERLAYS, position = 9,
		description = "The marker color for all Ocellus Transition styles")
	default Color ocellusMarkerColor()
	{
		return Color.WHITE;
	}

	@ConfigItem(keyName = "ocellusMarkerIcon", name = "    Quadrant Icon", section = OVERLAYS, position = 10,
		description = "Show the god symbol for the quadrant marked by Ocellus Transition")
	default boolean ocellusMarkerIcon()
	{
		return true;
	}

	@ConfigSection(name = "Metronome", description = "Count game ticks above you, bosses or both", position = 3)
	String METRONOME = "metronome";

	@ConfigItem(keyName = "ocellusMetronome", name = "Overhead Metronome", section = METRONOME, position = 0,
		description = "Use Toggle Hotkey anywhere to count above you. Hide Visual Metronome's number to see it")
	default boolean ocellusMetronome()
	{
		return false;
	}

	@ConfigItem(keyName = "overheadHotkey", name = "    Toggle Hotkey", section = METRONOME, position = 1,
		description = "Show or hide Overhead Metronome. Each RuneLite profile remembers your last choice on restart")
	default Keybind overheadHotkey()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(keyName = "overheadToggleChat", name = "    Show Toggles in Chat", section = METRONOME, position = 2,
		description = "Show a chat message when Toggle Hotkey turns Overhead Metronome on or off")
	default boolean overheadToggleChat()
	{
		return true;
	}

	@ConfigItem(keyName = "bossMetronome", name = "Show Boss Metronome", section = METRONOME, position = 3,
		description = "Count above selected bosses even when your own counter is off")
	default boolean bossMetronome()
	{
		return false;
	}

	@ConfigItem(keyName = "metronomeBosses", name = "    Bosses", section = METRONOME, position = 4,
		description = "Ctrl-click to add or remove bosses for Show Boss Metronome")
	default Set<MetronomeBoss> metronomeBosses()
	{
		return Set.of(MetronomeBoss.XARTH, MetronomeBoss.OCELLUS);
	}

	@Range(min = 2, max = 10)
	@ConfigItem(keyName = "ocellusBeats", name = "    Ticks Per Cycle", section = METRONOME, position = 5,
		description = "Overhead Metronome and Show Boss Metronome count from 1 to this number")
	default int ocellusBeats()
	{
		return 5;
	}

	@Range(min = 8, max = 64)
	@Units(Units.PIXELS)
	@ConfigItem(keyName = "ocellusBeatSize", name = "    Number Size", section = METRONOME, position = 6,
		description = "Applies to Overhead Metronome and Show Boss Metronome")
	default int ocellusBeatSize()
	{
		return 16;
	}

	@ConfigItem(keyName = "ocellusBeatColor", name = "    Number Color", section = METRONOME, position = 7,
		description = "Applies to Overhead Metronome and Show Boss Metronome")
	default Color ocellusBeatColor()
	{
		return Color.WHITE;
	}

	@ConfigSection(
		name = "Quartermaster",
		description = "Set your left-click quantity here or Shift-right-click in Alliance Supplies",
		position = 1
	)
	String SHOP = "quartermaster";

	enum Quantity
	{
		DEFAULT("Default"), ONE("Buy-1"), TWO("Buy-2"), THREE("Buy-3"), FIVE("Buy-5");

		private final String label;

		Quantity(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	enum UpToThree
	{
		DEFAULT, ONE, TWO, THREE;

		Quantity quantity()
		{
			return Quantity.valueOf(name());
		}

		@Override
		public String toString()
		{
			return quantity().toString();
		}
	}

	String HELP = "If the shop can't sell that many, left-click may buy one instead";

	@ConfigItem(keyName = "brew", name = "Saradomin Brew (4)", description = HELP, section = SHOP, position = 1)
	default Quantity brew()
	{
		return Quantity.ONE;
	}

	@ConfigItem(keyName = "restore", name = "Super Restore (4)", description = HELP, section = SHOP, position = 2)
	default UpToThree restore()
	{
		return UpToThree.THREE;
	}

	@ConfigItem(keyName = "prayer", name = "Prayer Potion (4)", description = HELP, section = SHOP, position = 3)
	default UpToThree prayer()
	{
		return UpToThree.DEFAULT;
	}

	@ConfigItem(keyName = "manta", name = "Manta Ray", description = HELP, section = SHOP, position = 4)
	default Quantity manta()
	{
		return Quantity.TWO;
	}

	@ConfigItem(keyName = "halibut", name = "Halibut", description = HELP, section = SHOP, position = 5)
	default Quantity halibut()
	{
		return Quantity.DEFAULT;
	}

	@ConfigItem(keyName = "krill", name = "Giant Krill", description = HELP, section = SHOP, position = 6)
	default Quantity krill()
	{
		return Quantity.DEFAULT;
	}
}

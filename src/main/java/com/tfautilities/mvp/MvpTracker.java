package com.tfautilities.mvp;

import com.google.gson.Gson;
import com.tfautilities.TfaUtilitiesConfig;
import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.ScriptEvent;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.util.Filepath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public class MvpTracker
{
	@FunctionalInterface
	public interface Directory
	{
		Filepath resolve() throws IOException;
	}

	private static final Logger LOG = LoggerFactory.getLogger(MvpTracker.class);
	private final Client client;
	private final TfaUtilitiesConfig config;
	private final ConfigManager configs;
	private final ChatMessageManager messages;
	private final ScheduledExecutorService executor;
	private final Gson gson;

	private Directory directory;
	private volatile boolean profileChanged;
	private long sessionProfileId;
	private int previousCount;
	private Set<String> pendingRoster;
	private MvpBoard.Reader reader;
	private Map<String, Object> pointsThisTick;
	private Map<String, Object> points;
	private MvpBoard last;

	@Inject
	MvpTracker(Client client, TfaUtilitiesConfig config, ConfigManager configs, ChatMessageManager messages,
		ScheduledExecutorService executor, Gson gson)
	{
		this.client = client;
		this.config = config;
		this.configs = configs;
		this.messages = messages;
		this.executor = executor;
		this.gson = gson;
	}

	public void startUp(Directory directory)
	{
		this.directory = directory;
		reset();
	}

	public void shutDown()
	{
		reset();
		directory = null;
	}

	private void reset()
	{
		previousCount = -1;
		pendingRoster = null;
		reader = null;
		pointsThisTick = null;
		points = null;
		last = null;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		switch (event.getGameState())
		{
			case LOGGING_IN:
			case LOGIN_SCREEN:
			case HOPPING:
			case CONNECTION_LOST:
				reset();
				break;
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		profileChanged = true;
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		profileChanged = true;
	}

	private boolean sameProfile()
	{
		return configs.getProfile().getId() == sessionProfileId && !profileChanged;
	}

	@Subscribe
	public void onPluginMessage(PluginMessage event)
	{
		if (!"the-fractured-archive".equals(event.getNamespace()) || !"raidCompletedPoints".equals(event.getName()))
		{
			return;
		}
		Map<String, Object> data = event.getData();
		if (data == null || !(data.get("totalPoints") instanceof Number) || !(data.get("personalPoints") instanceof Number))
		{
			return;
		}
		int team = ((Number) data.get("totalPoints")).intValue();
		int mine = ((Number) data.get("personalPoints")).intValue();
		if (team > 0 && mine <= team)
		{
			pointsThisTick = Map.of("team", team, "mine", mine, "accurate", Boolean.TRUE.equals(data.get("accurate")));
		}
	}

	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		switch (event.getScriptId())
		{
			case MvpBoard.Reader.MVP:
			case MvpBoard.Reader.COUNT:
			case MvpBoard.Reader.ROW:
			case MvpBoard.Reader.TOTAL:
				if (reader == null)
				{
					reader = new MvpBoard.Reader();
				}
				ScriptEvent script = event.getScriptEvent();
				reader.add(event.getScriptId(), script == null ? null : script.getArguments());
				break;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (profileChanged)
		{
			profileChanged = false;
			reset();
		}
		if (previousCount < 0)
		{
			sessionProfileId = configs.getProfile().getId();
		}
		int count = client.getVarpValue(VarPlayerID.TOTAL_COMPLETED_THEFRACTUREDARCHIVE);
		if (count != previousCount)
		{
			pendingRoster = previousCount >= 0 && count == previousCount + 1 && sameProfile() ? roster() : null;
			previousCount = count;
			points = null;
			last = null;
		}
		if (pendingRoster != null && pointsThisTick != null)
		{
			points = pointsThisTick;
		}
		pointsThisTick = null;
		MvpBoard.Reader frame = reader;
		reader = null;
		if (frame == null || pendingRoster == null)
		{
			return;
		}
		Player local = client.getLocalPlayer();
		Instant now = Instant.now();
		MvpBoard board = frame.finish(pendingRoster, local == null ? null : local.getName(), client.getWorld(), now, points);
		if (board == null)
		{
			return;
		}
		boolean summary = config.mvpSummary();
		boolean save = config.exportMvpBoards();
		if (!sameProfile())
		{
			reset();
			return;
		}
		pendingRoster = null;
		points = null;
		last = board;
		if (summary)
		{
			for (MvpBoard.Row row : board.rows)
			{
				if (MvpBoard.key(row.name).equals(MvpBoard.key(board.me)))
				{
					chat("MVP " + board.mvp + " · You " + board.stats(row) + " · " + highlight("::tfamvp"));
					break;
				}
			}
		}
		if (save && sameProfile())
		{
			long profileId = sessionProfileId;
			Directory location = directory;
			executor.execute(() -> export(location, profileId, now.toEpochMilli(), board));
		}
	}

	private Set<String> roster()
	{
		Set<String> names = new HashSet<>();
		for (int i = 0; i < MvpBoard.MAX_PLAYERS; ++i)
		{
			if (client.getVarbitValue(VarbitID.TFA_CLIENT_P0 + i) > 0)
			{
				String name = client.getVarcStrValue(VarClientID.TFA_CLIENT_NAME0 + i);
				if (name == null || name.isBlank() || !names.add(MvpBoard.key(name)))
				{
					return null;
				}
			}
		}
		return names.isEmpty() ? null : names;
	}

	private void export(Directory location, long profileId, long millis, MvpBoard board)
	{
		try
		{
			BoardFiles.write(location.resolve(), profileId, millis, gson.toJson(board));
		}
		catch (IOException | RuntimeException e)
		{
			LOG.warn("Could not save TFA MVP board", e);
			chat("Could not save the MVP board. Check RuneLite's log.");
		}
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if (!"tfamvp".equalsIgnoreCase(event.getCommand()))
		{
			return;
		}
		MvpBoard board = last;
		if (board == null || !sameProfile())
		{
			chat("No complete board yet. Open the MVP board before anyone leaves the vault.");
			return;
		}
		chat("MVP " + board.mvp + String.format(Locale.ROOT, " · Team damage %,d", board.total.get("damage")));
		for (MvpBoard.Row row : board.rows)
		{
			chat(row.name + " " + board.stats(row));
		}
	}

	private static String highlight(String text)
	{
		return new ChatMessageBuilder().append(ChatColorType.HIGHLIGHT).append(text).append(ChatColorType.NORMAL).build();
	}

	private void chat(String text)
	{
		messages.queue(QueuedMessage.builder().type(ChatMessageType.GAMEMESSAGE)
			.runeLiteFormattedMessage("[TFA] " + text).build());
	}
}

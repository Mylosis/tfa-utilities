package com.tfautilities.encounter;

import com.tfautilities.TfaUtilitiesConfig;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Renderable;
import net.runelite.api.WorldView;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.callback.RenderCallback;
import net.runelite.client.callback.RenderCallbackManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.game.NpcUtil;

@Singleton
public class EncounterTracker implements RenderCallback
{
	private final TfaUtilitiesConfig config;
	private final NpcUtil npcUtil;
	private final RenderCallbackManager callbacks;
	private final ClientThread clientThread;
	private final EarlyDeathTracker predictions;
	private final Client client;

	private boolean running;
	private boolean registered;
	private volatile boolean outsideInstance;
	private volatile boolean jellies;
	private volatile boolean corpses;
	private volatile boolean binders;
	private volatile boolean imps;
	private volatile boolean keepOverheads;

	@Inject
	public EncounterTracker(TfaUtilitiesConfig config, NpcUtil npcUtil, RenderCallbackManager callbacks,
		ClientThread clientThread, EarlyDeathTracker predictions, Client client)
	{
		this.config = config;
		this.npcUtil = npcUtil;
		this.callbacks = callbacks;
		this.clientThread = clientThread;
		this.predictions = predictions;
		this.client = client;
	}

	public synchronized void startUp()
	{
		outsideInstance = false;
		running = true;
		refresh(true);
	}

	public synchronized void shutDown()
	{
		running = false;
		refresh(true);
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		WorldView view = client.getTopLevelWorldView();
		outsideInstance = view != null && !view.isInstance();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		outsideInstance = false;
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (TfaUtilitiesConfig.GROUP.equals(event.getGroup()) && (event.getKey() == null
			|| event.getKey().startsWith("hideDead")))
		{
			clientThread.invoke(() -> refresh(false));
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		clientThread.invoke(() -> refresh(true));
	}

	private synchronized void refresh(boolean resetHistory)
	{
		boolean wasPredicting = predicting();
		jellies = running && config.hideDeadJellies();
		corpses = running && config.hideDeadCorpses();
		binders = running && config.hideDeadBinders();
		imps = running && config.hideDeadImps();
		keepOverheads = config.hideDeadKeepOverheads();
		boolean active = predicting() || imps;
		if (resetHistory || predicting() != wasPredicting)
		{
			clientThread.invoke(this::configurePredictions);
		}
		if (active != registered)
		{
			if (active)
			{
				callbacks.register(this);
			}
			else
			{
				callbacks.unregister(this);
			}
			registered = active;
		}
	}

	private boolean predicting()
	{
		return jellies || corpses || binders;
	}

	private synchronized void configurePredictions()
	{
		predictions.configure(predicting());
	}

	@Override
	public boolean addEntity(Renderable renderable, boolean ui)
	{
		if (outsideInstance || (ui && keepOverheads) || !(renderable instanceof NPC))
		{
			return true;
		}

		NPC npc = (NPC) renderable;
		int id = npc.getId();
		boolean predict = predictionEnabled(id);
		if (!predict && !(imps && id == NpcID.TFA_DAGONHAI_DEMON))
		{
			return true;
		}
		if (!npc.isDead()) return !predict || !predictions.hidden(npc);
		int ratio = npc.getHealthRatio();
		boolean dyingCorpse = ratio == -1 && (id == NpcID.TFA_XARTH_CORPSE || id == NpcID.TFA_XARTH_CORPSE_DOUSED)
			&& npc.getAnimation() == AnimationID.XARTH_CORPSE_DEATH_01;
		return (ratio != 0 && !dyingCorpse) || !npcUtil.isDying(npc);
	}

	public boolean hiddenEarly(NPC npc)
	{
		return predictionEnabled(npc.getId()) && predictions.hidden(npc);
	}

	private boolean predictionEnabled(int id)
	{
		switch (id)
		{
			case NpcID.TFA_JELLY_MINION:
				return jellies;
			case NpcID.TFA_XARTH_CORPSE:
			case NpcID.TFA_XARTH_CORPSE_DOUSED:
				return corpses;
			case NpcID.TFA_MOIA_MINION:
				return binders;
			default:
				return false;
		}
	}
}

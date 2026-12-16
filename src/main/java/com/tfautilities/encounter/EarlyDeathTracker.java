package com.tfautilities.encounter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.NPC;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.FakeXpDrop;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;
import static com.tfautilities.encounter.KillPrediction.SKILLS;

@Singleton
public class EarlyDeathTracker
{
	private static final class Life
	{
		final int spawnTick;
		int damage;
		int until = -1;

		Life(int spawnTick)
		{
			this.spawnTick = spawnTick;
		}
	}

	private final Client client;
	private final Map<NPC, Life> lives = new IdentityHashMap<>();
	private final int[] previous = new int[SKILLS.size()];
	private boolean enabled;
	private int baseline = -1;
	private int animation;
	private NPC target;
	private boolean ambiguous;

	@Inject
	EarlyDeathTracker(Client client)
	{
		this.client = client;
	}

	void configure(boolean enabled)
	{
		this.enabled = enabled;
		clear();
	}

	private void clear()
	{
		if (!lives.isEmpty()) lives.clear();
		baseline = -1;
		target = null;
		ambiguous = false;
	}

	boolean hidden(NPC npc)
	{
		if (!enabled) return false;
		Life life = lives.get(npc);
		return life != null && life.until > client.getTickCount();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		clear();
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		NPC npc = event.getNpc();
		if (!enabled || client.getGameState() != GameState.LOGGED_IN || npc.getWorldView() != client.getTopLevelWorldView()
			|| KillPrediction.maxHp(npc.getId(), npc.getCombatLevel()) == 0) return;
		lives.put(npc, new Life(client.getTickCount()));
	}

	@Subscribe
	public void onNpcChanged(NpcChanged event)
	{
		NPC npc = event.getNpc();
		if (lives.containsKey(npc) && KillPrediction.maxHp(npc.getId(), npc.getCombatLevel()) == 0)
		{
			lives.remove(npc);
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		lives.remove(event.getNpc());
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		Life life = lives.get(event.getActor());
		if (life == null) return;
		Hitsplat hit = event.getHitsplat();
		life.damage = KillPrediction.damageAfter(life.damage, hit.getHitsplatType(), hit.getAmount());
		if (life.damage < 0)
		{
			lives.remove(event.getActor());
		}
		else if (hit.isMine() && life.until >= 0)
		{
			NPC npc = (NPC) event.getActor();
			if (life.damage < KillPrediction.maxHp(npc.getId(), npc.getCombatLevel())) life.until = -1;
		}
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		if (lives.isEmpty() || event.getActor() != client.getLocalPlayer()) return;
		int id = event.getActor().getAnimation();
		if (!KillPrediction.supported(id)) return;
		Actor interacting = event.getActor().getInteracting();
		if (target != null || !(interacting instanceof NPC))
		{
			ambiguous = true;
			return;
		}
		target = (NPC) interacting;
		animation = id;
	}

	@Subscribe
	public void onFakeXpDrop(FakeXpDrop event)
	{
		if (enabled) ambiguous = true;
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!enabled) return;
		if (lives.isEmpty() || client.getGameState() != GameState.LOGGED_IN)
		{
			clear();
			return;
		}
		int tick = client.getTickCount();
		boolean cast = !ambiguous && baseline == tick - 1 && lives.containsKey(target)
			&& client.getLocalPlayer() != null && client.getLocalPlayer().getInteracting() == target;
		Map<Skill, Integer> xp = cast ? new EnumMap<>(Skill.class) : null;
		for (int i = 0; i < SKILLS.size(); i++)
		{
			Skill skill = SKILLS.get(i);
			int value = client.getSkillExperience(skill);
			if (cast && value > previous[i]) xp.put(skill, value - previous[i]);
			previous[i] = value;
		}
		baseline = tick;
		if (cast && xp.containsKey(Skill.HITPOINTS)) evaluate(tick, xp);
		target = null;
		ambiguous = false;
	}

	private void evaluate(int tick, Map<Skill, Integer> xp)
	{
		WorldView view = client.getTopLevelWorldView();
		if (view == null || !view.isInstance() || target.getWorldView() != view || target.isDead()) return;
		int partySize = 0;
		for (int i = 0; i < 8; i++)
		{
			if (client.getVarbitValue(VarbitID.TFA_CLIENT_P0 + i) > 0) partySize++;
		}
		List<KillPrediction.Mob> scene = new ArrayList<>();
		List<NPC> candidates = new ArrayList<>();
		for (NPC npc : view.npcs())
		{
			if (!KillPrediction.barrage(animation) && npc != target) continue;
			Life life = lives.get(npc);
			if (KillPrediction.finished(npc.isDead(), npc.getHealthRatio(), life == null ? -1 : life.damage,
				npc.getId(), npc.getCombatLevel())) continue;
			WorldArea area = npc.getWorldArea();
			scene.add(new KillPrediction.Mob(npc.getIndex(), npc.getId(), area.getX(), area.getY(),
				Math.max(area.getWidth(), area.getHeight()), life == null ? -1 : life.damage,
				npc.getHealthRatio(), npc.getHealthScale(), npc.getCombatLevel(), life == null ? -1 : tick - life.spawnTick));
			if (life != null) candidates.add(npc);
		}
		List<Integer> predicted = KillPrediction.predict(animation, target.getIndex(), partySize, xp, scene);
		for (NPC npc : candidates)
		{
			if (predicted.contains(npc.getIndex())) lives.get(npc).until = tick + KillPrediction.MAX_LEAD + 1;
		}
	}
}

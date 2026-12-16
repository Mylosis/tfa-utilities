package com.tfautilities.ocellus;

import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.util.Text;

final class LocalRevival
{
	private static final int DEAD = 30;
	private static final int FULL = 27;
	private static final int AWAY = 31;

	private int slot;
	private String name;
	private int lastTick;
	private boolean revived;

	void reset()
	{
		slot = 0;
		name = null;
		revived = false;
	}

	boolean alive(Client client, Player player, boolean inBossRoom)
	{
		if (!inBossRoom || player == null)
		{
			reset();
			return player != null && !player.isDead() && client.getBoostedSkillLevel(Skill.HITPOINTS) > 0;
		}
		boolean spectating = client.getVarbitValue(VarbitID.TFA_CLIENT_SPECTATE_MODE) != 0;
		boolean hasHp = client.getBoostedSkillLevel(Skill.HITPOINTS) > 0;
		if (!player.isDead())
		{
			reset();
			return hasHp && !spectating;
		}

		int status = client.getVarbitValue(VarbitID.TFA_CLIENT_PARTYSTATUS);
		int local = client.getVarbitValue(VarbitID.TFA_CLIENT_PARTYSLOT);
		String self = key(player.getName());
		if ((status != 1 && status != 2) || local < 1 || local > 8 || self.isEmpty()
			|| !self.equals(key(client.getVarcStrValue(VarClientID.TFA_CLIENT_NAME0 + local - 1))))
		{
			reset();
			return false;
		}
		int tick = client.getTickCount();
		if (local != slot || !self.equals(name) || tick != lastTick + 1) reset();
		lastTick = tick;
		int orb = client.getVarbitValue(VarbitID.TFA_CLIENT_P0 + local - 1);
		if (orb == DEAD && spectating)
		{
			slot = local;
			name = self;
			revived = false;
			return false;
		}
		if (slot == 0) return false;
		if (!revived && orb == DEAD) return false;
		if (!hasHp)
		{
			reset();
			return false;
		}
		if (orb == FULL) revived = true;
		if (revived && orb == AWAY) return false;
		if (!revived || orb < 2 || orb > FULL)
		{
			reset();
			return false;
		}
		return !spectating;
	}

	boolean revived()
	{
		return revived;
	}

	private static String key(String name)
	{
		return name == null ? "" : Text.standardize(name.replace('_', ' '));
	}
}

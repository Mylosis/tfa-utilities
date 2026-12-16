package com.tfautilities.encounter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.HitsplatID;
import net.runelite.api.Skill;
import net.runelite.api.gameval.AnimationID;
import static net.runelite.api.gameval.NpcID.*;

final class KillPrediction
{
	static final int MAX_LEAD = 4;
	static final List<Skill> SKILLS = List.of(Skill.HITPOINTS, Skill.MAGIC, Skill.RANGED,
		Skill.DEFENCE, Skill.ATTACK, Skill.STRENGTH);
	private static final int REGEN_TICKS = 100;

	static int damageAfter(int damage, int type, int amount)
	{
		if (damage < 0 || amount <= 0) return damage;
		return type == HitsplatID.DAMAGE_ME || type == HitsplatID.DAMAGE_OTHER || type == HitsplatID.DAMAGE_MAX_ME
			? damage + amount : -1;
	}

	static boolean finished(boolean dead, int ratio, int damage, int id, int level)
	{
		if (!dead) return false;
		int max = maxHp(id, level);
		return ratio == 0 || (max > 0 && damage >= max);
	}

	static final class Mob
	{
		final int index, id, x, y, size, damage, ratio, scale, level, age;

		Mob(int index, int id, int x, int y, int size, int damage, int ratio, int scale, int level, int age)
		{
			this.index = index;
			this.id = id;
			this.x = x;
			this.y = y;
			this.size = size;
			this.damage = damage;
			this.ratio = ratio;
			this.scale = scale;
			this.level = level;
			this.age = age;
		}

		boolean touches(Mob target, int radius)
		{
			return x <= target.x + radius && x + size > target.x - radius
				&& y <= target.y + radius && y + size > target.y - radius;
		}

		int remaining()
		{
			if (damage < 0 || age < 0 || age + MAX_LEAD >= REGEN_TICKS || ratio == 0)
			{
				return -1;
			}
			int max = maxHp(id, level);
			if (max <= damage) return -1;
			int hp = max - damage;
			if (ratio > 0 && (scale <= 1 || ratio != 1 + hp * (scale - 1) / max)) return -1;
			return hp;
		}
	}

	static int maxHp(int id, int level)
	{
		switch (id)
		{
			case TFA_JELLY_MINION:
				return level == 101 ? 75 : 0;
			case TFA_XARTH_CORPSE:
			case TFA_XARTH_CORPSE_DOUSED:
				return level == 89 ? 62 : 0;
			case TFA_MOIA_MINION:
				return level == 143 ? 135 : level == 149 ? 170 : level == 135 ? 95 : 0;
			default:
				return 0;
		}
	}

	static boolean barrage(int animation)
	{
		return animation == AnimationID.ZAROS_VERTICAL_CASTING
			|| animation == AnimationID.ZAROS_VERTICAL_CASTING_WALKMERGE;
	}

	static boolean supported(int animation)
	{
		return barrage(animation) || animation == AnimationID.HUMAN_SPELLCAST_GRASP
			|| animation == AnimationID.SNAKEBOSS_BLOWPIPE_ATTACK
			|| animation == AnimationID.SNAKEBOSS_BLOWPIPE_ATTACK_ORNAMENT;
	}

	private static boolean corpse(int id)
	{
		return id == TFA_XARTH_CORPSE || id == TFA_XARTH_CORPSE_DOUSED;
	}

	static List<Integer> predict(int animation, int targetIndex, int partySize, Map<Skill, Integer> xp, List<Mob> scene)
	{
		if (!supported(animation) || partySize < 1 || partySize > 8) return List.of();
		Mob target = null;
		for (Mob mob : scene)
		{
			if (mob.index == targetIndex) target = mob;
		}
		if (target == null || target.remaining() <= 0) return List.of();

		int required = 0;
		List<Integer> victims = new ArrayList<>();
		for (Mob mob : scene)
		{
			if (mob != target)
			{
				if (!barrage(animation)) continue;
				if (mob.id != target.id && !(corpse(mob.id) && corpse(target.id)))
				{
					if (mob.touches(target, 2)) return List.of();
					continue;
				}
				if (!mob.touches(target, 1)) return List.of();
			}
			int hp = mob.remaining();
			if (hp <= 0 || mob.size != 1 || victims.size() == 9) return List.of();
			victims.add(mob.index);
			required += hp;
		}
		if (barrage(animation) && victims.size() < 2) return List.of();
		return exactDamage(animation, corpse(target.id), xp, required) ? victims : List.of();
	}

	private static boolean matches(int xp, int numerator, int denominator)
	{
		return xp > 0 && Math.abs((long) xp * denominator - numerator) < denominator;
	}

	private static boolean exactDamage(int animation, boolean xarth, Map<Skill, Integer> xp, int damage)
	{
		int hp = xp.getOrDefault(Skill.HITPOINTS, 0);
		int magic = xp.getOrDefault(Skill.MAGIC, 0);
		int defence = xp.getOrDefault(Skill.DEFENCE, 0);
		int factor = xarth ? 102 : 100;
		if (!matches(hp, damage * factor * 4, 300)) return false;
		if (barrage(animation))
		{
			boolean defensive = defence > 0;
			if (defensive && !matches(defence, damage * factor, 100)) return false;
			if (xp.size() != (defensive ? 3 : 2)) return false;
			int scaled = damage * factor * (defensive ? 4 : 6);
			return matches(magic, 51 * 300 + scaled, 300) || matches(magic, 52 * 300 + scaled, 300);
		}
		if (xp.size() != 2) return false;
		if (animation == AnimationID.HUMAN_SPELLCAST_GRASP)
		{
			return matches(magic, 4700 + damage * factor * 2, 100);
		}
		return matches(xp.getOrDefault(Skill.RANGED, 0), damage * factor * 4, 100);
	}
}

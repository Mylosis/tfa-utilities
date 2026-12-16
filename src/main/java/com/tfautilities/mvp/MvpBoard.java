package com.tfautilities.mvp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.client.util.Text;

final class MvpBoard
{
	static final int MAX_PLAYERS = 8;

	static final class Row
	{
		final String name;
		final int damage;
		final int shield;
		final int deaths;
		final int mvps;

		Row(String name, int damage, int shield, int deaths, int mvps)
		{
			this.name = name;
			this.damage = damage;
			this.shield = shield;
			this.deaths = deaths;
			this.mvps = mvps;
		}
	}

	final String raid = "The Fractured Archive";
	final String at;
	final String me;
	final int world;
	final String mvp;
	final List<Row> rows;
	final Map<String, Integer> total;
	final Map<String, Object> points;

	private MvpBoard(Instant time, String me, int world, Reader reader, Map<String, Object> points)
	{
		at = time.toString();
		this.me = me;
		this.world = world;
		mvp = reader.mvp;
		rows = List.copyOf(reader.rows);
		total = reader.total;
		this.points = points;
	}

	static String key(String name)
	{
		return Text.standardize(name.replace('_', ' '));
	}

	String stats(Row row)
	{
		int damage = total.get("damage");
		return String.format(Locale.ROOT, "%,d dealt (%.1f%%) · %,d taken · %d %s · %d boss %s",
			row.damage, damage == 0 ? 0.0 : 100.0 * row.damage / damage, row.shield,
			row.deaths, row.deaths == 1 ? "death" : "deaths", row.mvps, row.mvps == 1 ? "MVP" : "MVPs");
	}

	static final class Reader
	{
		static final int MVP = 10128;
		static final int COUNT = 10131;
		static final int ROW = 10136;
		static final int TOTAL = 10137;

		private String mvp;
		private int expected;
		private final List<Row> rows = new ArrayList<>();
		private Map<String, Integer> total;
		private boolean invalid;

		void add(int id, Object[] args)
		{
			if (invalid || args == null || args.length < 2 || !Integer.valueOf(id).equals(args[0]))
			{
				invalid = true;
				return;
			}
			switch (id)
			{
				case MVP:
					invalid = mvp != null || !name(args[1]);
					if (!invalid)
					{
						mvp = (String) args[1];
					}
					break;
				case COUNT:
					invalid = expected != 0 || !(args[1] instanceof Integer)
						|| (int) args[1] < 1 || (int) args[1] > MAX_PLAYERS;
					if (!invalid)
					{
						expected = (int) args[1];
					}
					break;
				case ROW:
					invalid = rows.size() >= MAX_PLAYERS || args.length < 7 || !Integer.valueOf(rows.size()).equals(args[1])
						|| !name(args[2]) || !numbers(args, 3, 7);
					if (!invalid)
					{
						rows.add(new Row((String) args[2], (int) args[3], (int) args[4], (int) args[5], (int) args[6]));
					}
					break;
				case TOTAL:
					invalid = total != null || !numbers(args, 1, 4);
					if (!invalid)
					{
						total = Map.of("damage", (int) args[1], "shield", (int) args[2], "deaths", (int) args[3]);
					}
					break;
			}
		}

		MvpBoard finish(Set<String> roster, String me, int world, Instant time, Map<String, Object> points)
		{
			if (invalid || mvp == null || total == null || rows.isEmpty() || (expected != 0 && expected != rows.size()))
			{
				return null;
			}
			Set<String> names = new HashSet<>();
			long damage = 0;
			long taken = 0;
			long deaths = 0;
			for (Row row : rows)
			{
				names.add(key(row.name));
				damage += row.damage;
				taken += row.shield;
				deaths += row.deaths;
			}
			if (names.size() != rows.size() || !names.equals(roster) || !names.contains(key(mvp))
				|| me == null || !names.contains(key(me)) || damage != total.get("damage")
				|| taken != total.get("shield") || deaths != total.get("deaths"))
			{
				return null;
			}
			return new MvpBoard(time, me, world, this, points);
		}

		private static boolean name(Object value)
		{
			return value instanceof String && !key((String) value).isBlank() && ((String) value).length() <= 32;
		}

		private static boolean numbers(Object[] args, int start, int end)
		{
			if (args.length < end)
			{
				return false;
			}
			for (int i = start; i < end; ++i)
			{
				if (!(args[i] instanceof Integer) || (int) args[i] < 0)
				{
					return false;
				}
			}
			return true;
		}
	}
}

package com.tfautilities.party;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.runelite.client.util.Text;

final class PartyOrder
{
	private static final int MISSING_GRACE = 15;
	private static final int LOBBY_LIMIT = 200;

	static final class Notice
	{
		final String heading;
		final String detail;
		final boolean next;

		Notice(String heading, String detail, boolean next)
		{
			this.heading = heading;
			this.detail = detail;
			this.next = next;
		}
	}

	private int completions = -1;
	private List<String> previous = List.of();
	private List<String> original = List.of();
	private List<String> lastInside = List.of();
	private int myIndex = -1;
	private int stable;
	private int lobbyTicks;

	void reset()
	{
		completions = -1;
		original = previous = lastInside = List.of();
		myIndex = -1;
		stable = lobbyTicks = 0;
	}

	static String name(@Nullable String raw)
	{
		return raw == null ? "" : Text.removeTags(raw).replace('\u00a0', ' ').replace('_', ' ').trim();
	}

	static List<String> lobbyNames(@Nullable String text)
	{
		if (text == null)
		{
			return List.of();
		}
		List<String> names = new ArrayList<>();
		boolean empty = false;
		for (String row : text.split("<br>"))
		{
			String member = name(row);
			if (member.isEmpty() || member.equals("-"))
			{
				empty = true;
			}
			else if (empty || names.contains(member) || names.size() >= 8)
			{
				return List.of();
			}
			else
			{
				names.add(member);
			}
		}
		return names;
	}

	void atOcellus(int count, String me, List<String> members)
	{
		if (count != completions)
		{
			boolean clear = completions >= 0 && count == completions + 1 && members.size() > 1
				&& members.equals(previous) && members.contains(me);
			original = clear ? List.copyOf(members) : List.of();
			clearVault();
			myIndex = original.indexOf(me);
			completions = count;
			stable = 0;
		}
		previous = members;
	}

	boolean tracking()
	{
		return myIndex >= 0;
	}

	private boolean settled(String me, List<String> members, int ticks)
	{
		if (!tracking() || !original.get(myIndex).equals(me) || !members.contains(me)
			|| !original.containsAll(members))
		{
			stable = 0;
			previous = List.of();
			return false;
		}
		stable = members.equals(previous) ? stable + 1 : 1;
		previous = members;
		return stable >= ticks;
	}

	void clearVault()
	{
		lastInside = original;
	}

	@Nullable
	Notice vault(String me, List<String> members, ExitOrder mode, Set<String> departed, Set<String> missing)
	{
		if (!settled(me, members, 1))
		{
			clearVault();
			return null;
		}
		List<String> prior = lastInside;
		lastInside = new ArrayList<>(members);
		lastInside.removeAll(departed);
		if (mode == ExitOrder.OFF)
		{
			return null;
		}
		int limit = mode == ExitOrder.LEADER_FIRST ? Math.min(myIndex, 1) : myIndex;
		List<String> ahead = new ArrayList<>(original.subList(0, limit));
		ahead.retainAll(lastInside);
		String heading = mode == ExitOrder.LEADER_FIRST ? mode.toString() : "Exit order " + (myIndex + 1) + "/" + original.size();
		if (ahead.isEmpty())
		{
			for (int i = 0; i < limit; i++)
			{
				String name = original.get(i);
				if (prior.contains(name) && !departed.contains(name) && !missing.contains(name))
				{
					return null;
				}
			}
			return new Notice(heading, "Your turn", true);
		}
		ahead.removeAll(missing);
		if (ahead.isEmpty())
		{
			return new Notice(heading, "Checking exit...", false);
		}
		if (mode == ExitOrder.PARTY_ORDER)
		{
			heading = "Exit " + (myIndex + 1) + "/" + original.size() + " (" + ahead.size() + " ahead)";
		}
		return new Notice(heading, "Wait for " + ahead.get(0), false);
	}

	@Nullable
	Notice lobby(String me, List<String> members)
	{
		if (++lobbyTicks == 1)
		{
			stable = 0;
		}
		if (lobbyTicks > LOBBY_LIMIT)
		{
			reset();
			return null;
		}
		List<String> matched = new ArrayList<>(members.size());
		for (String name : members)
		{
			for (String raider : original)
			{
				if (raider.equalsIgnoreCase(name) && !matched.contains(raider))
				{
					matched.add(raider);
					break;
				}
			}
		}
		members = matched.size() == members.size() ? matched : List.of();
		boolean smaller = members.size() < original.size();
		if (!settled(me, members, smaller ? MISSING_GRACE : 2) || members.equals(original))
		{
			return null;
		}
		if (smaller)
		{
			List<String> absent = new ArrayList<>(original);
			absent.removeAll(members);
			return new Notice("Missing from last raid", absent.size() == 1 ? absent.get(0) : absent.size() + " teammates", false);
		}
		if (!original.get(0).equals(members.get(0)))
		{
			return new Notice("Leader changed", "Was " + original.get(0), false);
		}
		int newIndex = members.indexOf(me);
		return new Notice("Party order changed", myIndex == newIndex ? "Check party board"
			: "Your slot " + (myIndex + 1) + " to " + (newIndex + 1), false);
	}
}

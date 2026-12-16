package com.tfautilities.ocellus;

import net.runelite.api.gameval.NpcID;

public enum MetronomeBoss
{
	ARCHIVE_GUARDIAN("Guardian"),
	BORK("Bork"),
	EZEKIEL("Ezekiel"),
	DREADNOTH("Dreadnoth"),
	MOIA("Moia"),
	DAGONHAI("Dagon'hai"),
	XARTH("Xarth"),
	OCELLUS("Ocellus");

	private final String label;

	MetronomeBoss(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	static MetronomeBoss fromNpc(int id)
	{
		switch (id)
		{
			case NpcID.TFA_GUARDIAN:
			case NpcID.TFA_GUARDIAN_UNSHIELDED:
				return ARCHIVE_GUARDIAN;
			case NpcID.TFA_BORK:
				return BORK;
			case NpcID.TFA_EZEKIEL:
				return EZEKIEL;
			case NpcID.TFA_JELLY_BOSS:
				return DREADNOTH;
			case NpcID.TFA_MOIA:
				return MOIA;
			case NpcID.TFA_DAGONHAI_LEADER:
			case NpcID.TFA_DAGONHAI_LEADER_UNSHIELDED:
				return DAGONHAI;
			case NpcID.TFA_XARTH:
				return XARTH;
			case NpcID.TFA_OCELLUS_P1:
			case NpcID.TFA_OCELLUS_P2:
			case NpcID.TFA_OCELLUS_P3:
				return OCELLUS;
			default:
				return null;
		}
	}
}

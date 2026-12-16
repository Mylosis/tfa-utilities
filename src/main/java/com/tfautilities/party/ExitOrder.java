package com.tfautilities.party;

public enum ExitOrder
{
	OFF("Off"),
	PARTY_ORDER("Party order"),
	LEADER_FIRST("Leader only");

	private final String label;

	ExitOrder(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}

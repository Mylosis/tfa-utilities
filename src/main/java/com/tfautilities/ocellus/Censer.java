package com.tfautilities.ocellus;

import java.awt.image.BufferedImage;
import net.runelite.api.GameObject;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.client.util.ImageUtil;
import static net.runelite.api.gameval.ObjectID.*;

public enum Censer
{
	ANCIENT("Ancient", "zaros.png", TFA_OCELLUS_ARTIFACT_SPEC, TFA_OCELLUS_ARTIFACT_SPEC_INACTIVE),
	ARMADYL("Armadyl", "armadyl.png", TFA_OCELLUS_ARTIFACT_DAMAGE_RANGED, TFA_OCELLUS_ARTIFACT_DAMAGE_RANGED_INACTIVE),
	BANDOS("Bandos", "bandos.png", TFA_OCELLUS_ARTIFACT_DAMAGE_MELEE, TFA_OCELLUS_ARTIFACT_DAMAGE_MELEE_INACTIVE),
	SARADOMIN("Saradomin", "saradomin.png", TFA_OCELLUS_ARTIFACT_HEAL, TFA_OCELLUS_ARTIFACT_HEAL_INACTIVE);

	private static final int OFFSET = 11;
	private final String label;
	private final String resource;
	private final int active;
	private final int inactive;
	private BufferedImage icon;

	Censer(String label, String resource, int active, int inactive)
	{
		this.label = label;
		this.resource = resource;
		this.active = active;
		this.inactive = inactive;
	}

	BufferedImage icon()
	{
		if (icon == null) icon = ImageUtil.loadImageResource(Censer.class, resource);
		return icon;
	}

	private boolean matches(int id)
	{
		return id == active || id == inactive;
	}

	public static Censer inQuadrant(Tile[][] tiles, int x, int y, Point quadrant)
	{
		int col = x + quadrant.getX() * OFFSET;
		int row = y + quadrant.getY() * OFFSET;
		if (col < 0 || col >= tiles.length || row < 0 || row >= tiles[col].length) return null;
		Tile tile = tiles[col][row];
		if (tile == null) return null;
		Censer found = null;
		for (GameObject object : tile.getGameObjects())
		{
			if (object == null) continue;
			int id = object.getId();
			for (Censer censer : values())
			{
				if (!censer.matches(id)) continue;
				if (found != null && found != censer) return null;
				found = censer;
			}
		}
		return found;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public Point opposite(Tile[][] tiles, int x, int y)
	{
		Point result = null;
		for (int dx = -1; dx <= 1; dx += 2)
		{
			for (int dy = -1; dy <= 1; dy += 2)
			{
				int col = x + dx * OFFSET;
				int row = y + dy * OFFSET;
				if (col < 0 || col >= tiles.length || row < 0 || row >= tiles[col].length)
				{
					return null;
				}
				Tile tile = tiles[col][row];
				if (tile == null)
				{
					continue;
				}
				for (GameObject object : tile.getGameObjects())
				{
					if (object != null && matches(object.getId()))
					{
						if (result != null)
						{
							return null;
						}
						result = new Point(-dx, -dy);
						break;
					}
				}
			}
		}
		return result;
	}
}

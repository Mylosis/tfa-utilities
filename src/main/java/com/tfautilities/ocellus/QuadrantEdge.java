package com.tfautilities.ocellus;

import java.awt.Polygon;
import net.runelite.api.Perspective;
import net.runelite.api.Point;

final class QuadrantEdge
{
	private static final int RISE = 79;
	private static final int[][] RIM = {
		{192, 192}, {1588, 192}, {1588, 572}, {1212, 948}, {1076, 948}, {1076, 1076},
		{948, 1076}, {948, 1212}, {572, 1588}, {192, 1588}};

	private QuadrantEdge() {}

	private static double length(int i, int j)
	{
		return Math.hypot(RIM[i][0] - RIM[j][0], RIM[i][1] - RIM[j][1]);
	}

	static double arm(int i, int j)
	{
		i = corner(i);
		j = corner(j);
		int side = Math.min(i, j);
		boolean shortSide = side == 1 || side == RIM.length - 2;
		return shortSide ? .32 : 1.45 * Perspective.LOCAL_TILE_SIZE / length(i, j);
	}

	private static int corner(int i)
	{
		return i == 0 ? i : Math.max(1, Math.min(RIM.length - 1, i - 2));
	}

	@FunctionalInterface
	interface Projection
	{
		Point project(int dx, int dy, int aboveFloor);
	}

	static Polygon floorLanes(Point quadrant, Projection projection)
	{
		int x = quadrant.getX();
		int y = quadrant.getY();
		Point centre = projection.project(x * 192, y * 192, 0);
		Point horizontal = projection.project(x * 1600, y * 192, 0);
		Point vertical = projection.project(x * 192, y * 1600, 0);
		if (centre == null || horizontal == null || vertical == null) return null;
		Polygon lanes = new Polygon();
		lanes.addPoint(centre.getX(), centre.getY());
		boolean swap = x == y;
		Point first = swap ? vertical : horizontal;
		Point last = swap ? horizontal : vertical;
		lanes.addPoint(first.getX(), first.getY());
		lanes.addPoint(last.getX(), last.getY());
		return lanes;
	}

	static Polygon project(Point quadrant, Projection projection)
	{
		boolean swap = quadrant.getX() == quadrant.getY();
		Point[] path = new Point[RIM.length + 4];
		for (int i = 0; i < RIM.length; i++)
		{
			int x = RIM[i][swap ? 1 : 0];
			int y = RIM[i][swap ? 0 : 1];
			int index = i != 0 ? i + 2 : i;
			path[index] = projection.project(quadrant.getX() * x, quadrant.getY() * y, i == 0 ? 0 : RISE);
			if (i == 1 || i == RIM.length - 1)
			{
				int dx = quadrant.getX() * (x > y ? x - 12 : x);
				int dy = quadrant.getY() * (y > x ? y - 12 : y);
				int step = i == 1 ? -1 : 1;
				path[index + step] = projection.project(dx, dy, RISE);
				path[index + 2 * step] = projection.project(dx, dy, 0);
			}
		}
		for (Point p : path)
		{
			if (p == null) return null;
		}
		clipWall(path, 1, 1);
		clipWall(path, path.length - 1, -1);
		Polygon area = new Polygon();
		for (Point p : path)
		{
			area.addPoint(p.getX(), p.getY());
		}
		return area;
	}

	private static void clipWall(Point[] path, int foot, int step)
	{
		Point centre = path[0];
		Point rim = path[foot + 2 * step];
		Point turn = path[foot + 3 * step];
		double dx = path[foot].getX() - centre.getX();
		double dy = path[foot].getY() - centre.getY();
		double sx = turn.getX() - rim.getX();
		double sy = turn.getY() - rim.getY();
		double wx = rim.getX() - centre.getX();
		double wy = rim.getY() - centre.getY();
		double det = dx * sy - dy * sx;
		if (det == 0) return;
		double alongLane = (wx * sy - wy * sx) / det;
		double alongRim = (wx * dy - wy * dx) / det;
		if (alongLane > 0 && alongLane <= 1 && Math.abs(alongRim) <= 1)
		{
			Point hit = new Point((int) Math.round(centre.getX() + alongLane * dx),
				(int) Math.round(centre.getY() + alongLane * dy));
			path[foot] = path[foot + step] = path[foot + 2 * step] = hit;
		}
	}
}

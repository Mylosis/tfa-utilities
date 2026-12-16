package com.tfautilities.ocellus;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.TimeUnit;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;

public enum QuadrantStyle
{
	OUTLINE_ONLY("Outline", 199),
	CORNER_BRACKETS("Corners", 230),
	INNER_EDGES("Inner Edges", 201),
	MOSAIC("Mosaic", 68),
	GATE("Gate", 218),
	DOTTED_BORDER("Dots", 212),
	FULL_FILL("Full Fill", 64);

	public static final int FADE_MILLIS = 2400;
	private static final int ICON_OFFSET = 6 * Perspective.LOCAL_TILE_SIZE;
	private static final double DOT_SPACING = 10;
	private static final double MIN_DOT_DISTANCE = 5;
	private final String label;
	private final int opacity;

	QuadrantStyle(String label, int opacity)
	{
		this.label = label;
		this.opacity = opacity;
	}

	@Override
	public String toString()
	{
		return label;
	}

	static double fade(long elapsedNanos, int fadeMillis)
	{
		double t = fadeMillis <= 0 ? 1 : Math.min(1, Math.max(0, elapsedNanos) / (double) TimeUnit.MILLISECONDS.toNanos(fadeMillis));
		return t * t * (3 - 2 * t);
	}

	Color shade(Color color, long elapsedNanos, int fadeMillis)
	{
		int alpha = (int) Math.round(opacity * fade(elapsedNanos, fadeMillis));
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
	}

	Polygon project(Point quadrant, QuadrantEdge.Projection projection)
	{
		return this == INNER_EDGES ? QuadrantEdge.floorLanes(quadrant, projection)
			: QuadrantEdge.project(quadrant, projection);
	}

	public void render(Graphics2D graphics, Client client, LocalPoint centre, int plane, Point quadrant,
		Color color, long elapsedNanos, int fadeMillis, Censer destination)
	{
		int height = Perspective.getTileHeight(client, centre, plane);
		QuadrantEdge.Projection projection = (dx, dy, rise) ->
			Perspective.localToCanvas(client, centre.getX() + dx, centre.getY() + dy, height - rise);
		Polygon area = project(quadrant, projection);
		if (area != null)
		{
			draw(graphics, area, shade(color, elapsedNanos, fadeMillis), quadrant, projection);
			if (destination != null)
			{
				drawIcon(graphics, quadrant, projection, destination, fade(elapsedNanos, fadeMillis));
			}
		}
	}

	static void drawIcon(Graphics2D graphics, Point quadrant, QuadrantEdge.Projection projection,
		Censer destination, double fade)
	{
		Point point = projection.project(ICON_OFFSET * quadrant.getX(), ICON_OFFSET * quadrant.getY(), 0);
		if (point == null || fade <= 0) return;
		BufferedImage icon = destination.icon();
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setComposite(AlphaComposite.SrcOver.derive((float) fade));
			g.drawImage(icon, point.getX() - icon.getWidth() / 2, point.getY() - icon.getHeight() / 2, null);
		}
		finally
		{
			g.dispose();
		}
	}

	void draw(Graphics2D graphics, Polygon area, Color shade,
		Point quadrant, QuadrantEdge.Projection projection)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setColor(shade);
			if (this == FULL_FILL)
			{
				g.fillPolygon(area);
				return;
			}
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setStroke(stroke(2));
			switch (this)
			{
				case OUTLINE_ONLY:
					g.setStroke(stroke(1.5f));
					g.drawPolygon(area);
					break;
				case INNER_EDGES:
					g.draw(lanes(area));
					break;
				case CORNER_BRACKETS:
					brackets(g, area);
					break;
				case DOTTED_BORDER:
					dots(g, area);
					break;
				case MOSAIC:
					mosaic(g, area, quadrant, projection);
					break;
				case GATE:
					gate(g, area, shade);
					break;
			}
		}
		finally
		{
			g.dispose();
		}
	}

	private static BasicStroke stroke(float width)
	{
		return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
	}

	private Color tint(Color shade, int alpha)
	{
		return new Color(shade.getRed(), shade.getGreen(), shade.getBlue(),
			Math.round(shade.getAlpha() * (float) alpha / opacity));
	}

	private static Path2D lanes(Polygon area)
	{
		Path2D lines = new Path2D.Double();
		int last = area.npoints - 1;
		lines.moveTo(area.xpoints[last], area.ypoints[last]);
		lines.lineTo(area.xpoints[0], area.ypoints[0]);
		lines.lineTo(area.xpoints[1], area.ypoints[1]);
		return lines;
	}

	private void gate(Graphics2D g, Polygon area, Color shade)
	{
		g.clip(area);
		Path2D strips = lanes(area);
		int last = area.npoints - 1;
		int[] x = area.xpoints;
		int[] y = area.ypoints;
		strips.lineTo(.9 * between(x, 0, 1, 1.0 / 11) + .1 * x[last],
			.9 * between(y, 0, 1, 1.0 / 11) + .1 * y[last]);
		strips.closePath();
		g.setColor(tint(shade, 132));
		g.fill(strips);
		g.setColor(shade);
		g.setStroke(stroke(3));
		g.draw(lanes(area));
	}

	private static void mosaic(Graphics2D g, Polygon area, Point quadrant, QuadrantEdge.Projection projection)
	{
		final int tiles = 14;
		Point[] top = new Point[tiles + 1];
		Point[] bottom = new Point[tiles + 1];
		Path2D squares = new Path2D.Double();
		for (int j = 0; j <= tiles; j++)
		{
			for (int i = 0; i <= tiles; i++)
			{
				bottom[i] = projection.project(quadrant.getX() * (192 + i * Perspective.LOCAL_TILE_SIZE),
					quadrant.getY() * (192 + j * Perspective.LOCAL_TILE_SIZE), 0);
			}
			for (int i = (j + 1) % 2; i < tiles; i += 2)
			{
				if (top[i] == null || top[i + 1] == null || bottom[i] == null || bottom[i + 1] == null) continue;
				squares.moveTo(top[i].getX(), top[i].getY());
				squares.lineTo(top[i + 1].getX(), top[i + 1].getY());
				squares.lineTo(bottom[i + 1].getX(), bottom[i + 1].getY());
				squares.lineTo(bottom[i].getX(), bottom[i].getY());
				squares.closePath();
			}
			Point[] swap = top;
			top = bottom;
			bottom = swap;
		}
		g.clip(area);
		g.fill(squares);
	}

	private static void brackets(Graphics2D g, Polygon area)
	{
		Path2D marks = new Path2D.Double();
		int n = area.npoints;
		int wall = 2;
		for (int i : new int[]{0, 1, 2 + wall, n - 2 - wall, n - 1 - wall})
		{
			int end = i == 1 || i == n - 1 - wall ? i + wall : i;
			int prev = (i + n - 1) % n;
			int next = (end + 1) % n;
			double a = QuadrantEdge.arm(i, prev);
			double b = QuadrantEdge.arm(end, next);
			marks.moveTo(between(area.xpoints, i, prev, a), between(area.ypoints, i, prev, a));
			for (int k = i; k <= end; k++)
			{
				marks.lineTo(area.xpoints[k], area.ypoints[k]);
			}
			marks.lineTo(between(area.xpoints, end, next, b), between(area.ypoints, end, next, b));
		}
		g.draw(marks);
	}

	private static double between(int[] axis, int i, int j, double fraction)
	{
		return axis[i] + (axis[j] - axis[i]) * fraction;
	}

	private static void dots(Graphics2D g, Polygon area)
	{
		double[] lengths = new double[area.npoints];
		double perimeter = 0;
		for (int i = 0; i < area.npoints; i++)
		{
			int j = (i + 1) % area.npoints;
			lengths[i] = Math.hypot(area.xpoints[j] - area.xpoints[i], area.ypoints[j] - area.ypoints[i]);
			perimeter += lengths[i];
		}
		if (perimeter == 0) return;

		int count = Math.max(1, (int) Math.round(perimeter / DOT_SPACING));
		double spacing = perimeter / count;
		Ellipse2D dot = new Ellipse2D.Double();
		double start = 0;
		int i = 0;
		for (int k = 0; k < count; k++)
		{
			double distance = k * spacing;
			while (distance >= start + lengths[i])
			{
				start += lengths[i++];
			}
			int j = (i + 1) % area.npoints;
			double t = (distance - start) / lengths[i];
			double x = between(area.xpoints, i, j, t);
			double y = between(area.ypoints, i, j, t);
			if (k > 0 && (Point2D.distanceSq(x, y, dot.getCenterX(), dot.getCenterY()) < MIN_DOT_DISTANCE * MIN_DOT_DISTANCE
				|| Point2D.distanceSq(x, y, area.xpoints[0], area.ypoints[0]) < MIN_DOT_DISTANCE * MIN_DOT_DISTANCE))
			{
				continue;
			}
			dot.setFrame(x - 1.5, y - 1.5, 3, 3);
			g.fill(dot);
		}
	}
}

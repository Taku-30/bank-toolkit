package com.banktoolkit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;

/** Bank value over time. */
final class ValueChart extends JComponent
{
	private static final int LEFT = 58;
	private static final int RIGHT = 18;
	private static final int TOP = 34;
	private static final int BOTTOM = 28;

	private List<AccountData.Point> points = new ArrayList<>();
	private Theme theme = Theme.NATIVE;
	private int hover = -1;
	private double low;
	private double high;

	ValueChart()
	{
		MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				int best = -1;
				double dist = Double.MAX_VALUE;
				for (int i = 0; i < points.size(); i++)
				{
					double d = Math.abs(x(points.get(i)) - e.getX());
					if (d < dist)
					{
						dist = d;
						best = i;
					}
				}
				hover = best;
				repaint();
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover = -1;
				repaint();
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
	}

	void show(List<AccountData.Point> shown, Theme t)
	{
		points = shown;
		theme = t;
		hover = -1;
		repaint();
	}

	private double x(AccountData.Point p)
	{
		long from = points.get(0).time;
		long span = Math.max(1, points.get(points.size() - 1).time - from);
		return LEFT + (getWidth() - LEFT - RIGHT) * (double) (p.time - from) / span;
	}

	private double y(double value)
	{
		return getHeight() - BOTTOM - (getHeight() - TOP - BOTTOM) * (value - low) / (high - low);
	}

	@Override
	protected void paintComponent(Graphics g0)
	{
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(theme.slot);
		g.fillRect(0, 0, getWidth(), getHeight());
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		FontMetrics fm = g.getFontMetrics();
		if (points.size() < 2)
		{
			g.setColor(theme.dim);
			String s = "The chart starts after two bank visits at least an hour apart.";
			g.drawString(s, Math.max(6, (getWidth() - fm.stringWidth(s)) / 2), getHeight() / 2);
			g.dispose();
			return;
		}
		low = Double.MAX_VALUE;
		high = 0;
		for (AccountData.Point p : points)
		{
			low = Math.min(low, p.value);
			high = Math.max(high, p.value);
		}
		double step = niceStep(Math.max(high - low, Math.max(1, high * 0.02)) / 4);
		low = Math.floor(low / step) * step;
		high = Math.max(low + step, Math.ceil(high / step) * step);

		for (double v = low; v <= high + step / 2; v += step)
		{
			int py = (int) y(v);
			g.setColor(theme.edge);
			g.drawLine(LEFT, py, getWidth() - RIGHT, py);
			g.setColor(theme.dim);
			String s = Fmt.shortNum((long) v);
			g.drawString(s, LEFT - 8 - fm.stringWidth(s), py + 4);
		}
		g.setColor(theme.dim);
		g.drawString(Fmt.date(points.get(0).time), LEFT, getHeight() - 9);
		String end = Fmt.date(points.get(points.size() - 1).time);
		g.drawString(end, getWidth() - RIGHT - fm.stringWidth(end), getHeight() - 9);

		Path2D line = new Path2D.Double();
		for (int i = 0; i < points.size(); i++)
		{
			AccountData.Point p = points.get(i);
			if (i == 0)
			{
				line.moveTo(x(p), y(p.value));
			}
			else
			{
				line.lineTo(x(p), y(p.value));
			}
		}
		Color accent = theme.head;
		g.setColor(accent);
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(line);

		AccountData.Point p = points.get(hover >= 0 && hover < points.size() ? hover : points.size() - 1);
		g.fill(new Ellipse2D.Double(x(p) - 4, y(p.value) - 4, 8, 8));
		g.setColor(theme.text);
		g.drawString(Fmt.stamp(p.time) + ": " + Fmt.num(p.value) + " gp", LEFT, 20);
		g.dispose();
	}

	private static double niceStep(double raw)
	{
		double pow = Math.pow(10, Math.floor(Math.log10(Math.max(1, raw))));
		double f = raw / pow;
		return (f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10) * pow;
	}
}

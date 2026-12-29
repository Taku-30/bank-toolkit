package com.banktoolkit;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import net.runelite.client.ui.FontManager;

/** Price chart floating on top of RuneLite or the bank window, drawn in the bank window's theme. */
final class PriceCard extends JDialog
{
	private static final String[] RANGES = {"2h", "4h", "24h", "7d", "30d"};
	private static final int[] HOURS = {2, 4, 24, 7 * 24, 30 * 24};
	private static final String[] LOOKBACK = {"6h", "6h", "24h", "7d", "30d"};

	private final BankHost host;
	private final PriceHistory history;
	private final BankItem item;
	private final JPanel all = new JPanel(new BorderLayout());
	private final JPanel ranges = new JPanel(new GridLayout(1, RANGES.length, 3, 0));
	private final List<FlatButton> buttons = new ArrayList<>();
	private final FlatButton close = new FlatButton("×");
	private final Chart chart = new Chart();
	private Theme theme;
	private Color accent;
	private int range;
	private int request;

	PriceCard(Window owner, BankHost host, PriceHistory history, BankItem item)
	{
		super(owner);
		this.host = host;
		this.history = history;
		this.item = item;
		setUndecorated(true);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		String saved = host.getPref("chartRange", "1");
		range = saved.matches("[0-4]") ? Integer.parseInt(saved) : 1;

		for (int i = 0; i < RANGES.length; i++)
		{
			int n = i;
			FlatButton b = new FlatButton(RANGES[i]);
			b.addActionListener(e ->
			{
				range = n;
				host.setPref("chartRange", String.valueOf(n));
				load();
			});
			buttons.add(b);
			ranges.add(b);
		}
		ranges.setOpaque(false);
		ranges.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));
		close.setToolTipText("Close (Esc)");
		close.addActionListener(e -> dispose());
		chart.setLayout(null);
		chart.add(close);
		all.add(chart, BorderLayout.CENTER);
		all.add(ranges, BorderLayout.SOUTH);
		setContentPane(all);
		setSize(360, 290);
		getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
		applyTheme();
		load();
	}

	/** Follows the theme picked in the bank window, also while the card is open. */
	void applyTheme()
	{
		String name = host.getPref("theme", "");
		theme = Theme.NATIVE;
		for (Theme t : Theme.values())
		{
			if (t.name().equals(name))
			{
				theme = t;
			}
		}
		accent = theme == Theme.DARK || theme == Theme.BLACK ? theme.qty : theme.head;
		all.setBackground(theme.panel);
		all.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(theme == Theme.NATIVE ? theme.field.darker() : theme.edge),
			BorderFactory.createLineBorder(theme == Theme.NATIVE ? theme.edge : theme.panel, 2)));
		buttons.forEach(b -> b.theme(theme));
		close.theme(theme);
		all.repaint();
	}

	private Font font(boolean big)
	{
		if (theme == Theme.NATIVE)
		{
			return big ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont();
		}
		return new Font(Font.SANS_SERIF, big ? Font.BOLD : Font.PLAIN, big ? 14 : 11);
	}

	/** Beside the click, but fully inside the same screen. */
	void placeNear(Point click)
	{
		Rectangle screen = getOwner() == null ? getGraphicsConfiguration().getBounds() : getOwner().getGraphicsConfiguration().getBounds();
		int x = click.x + 14 + getWidth() > screen.x + screen.width ? click.x - 14 - getWidth() : click.x + 14;
		int y = click.y - getHeight() / 2;
		setLocation(Math.max(screen.x, x), Math.max(screen.y, Math.min(y, screen.y + screen.height - getHeight())));
	}

	/** Average price at one moment. */
	static final class Price
	{
		final long time;
		final double value;

		Price(long time, double value)
		{
			this.time = time;
			this.value = value;
		}
	}

	/**
	 * Midpoint of the high and low prices. A side without trades keeps its previous price,
	 * so the line does not jump between the two.
	 */
	static List<Price> average(List<PriceHistory.Point> points)
	{
		Double high = null;
		Double low = null;
		for (int i = points.size() - 1; i >= 0; i--)
		{
			high = points.get(i).avgHighPrice != null ? points.get(i).avgHighPrice : high;
			low = points.get(i).avgLowPrice != null ? points.get(i).avgLowPrice : low;
		}
		List<Price> out = new ArrayList<>();
		for (PriceHistory.Point p : points)
		{
			high = p.avgHighPrice != null ? p.avgHighPrice : high;
			low = p.avgLowPrice != null ? p.avgLowPrice : low;
			if (high != null || low != null)
			{
				out.add(new Price(p.timestamp, high == null ? low : low == null ? high : (high + low) / 2));
			}
		}
		return out;
	}

	private void load()
	{
		for (int i = 0; i < buttons.size(); i++)
		{
			buttons.get(i).setOn(i == range);
		}
		int run = ++request;
		chart.show(null, "Loading…");
		history.get(item.id, LOOKBACK[range], points ->
		{
			if (run != request)
			{
				return;
			}
			if (points == null)
			{
				chart.show(null, "Prices could not be loaded.");
				return;
			}
			long from = System.currentTimeMillis() / 1000 - HOURS[range] * 3600L;
			List<Price> shown = new ArrayList<>();
			for (Price p : average(points))
			{
				if (p.time >= from)
				{
					shown.add(p);
				}
			}
			chart.show(shown, shown.size() < 2 ? "Not enough trades in this period." : null);
		});
	}

	/** 5930000 becomes "5.93M", with as many decimals as the shown span needs. */
	static String axis(double v, double span)
	{
		double unit = v >= 1e9 ? 1e9 : v >= 1e6 ? 1e6 : v >= 1e4 ? 1e3 : 1;
		if (unit == 1)
		{
			return Fmt.num(Math.round(v));
		}
		int decimals = (int) Math.max(0, Math.min(3, Math.ceil(-Math.log10(Math.max(1, span) / 2 / unit)) + 1));
		return String.format(Locale.US, "%." + decimals + "f", v / unit) + (unit == 1e9 ? "B" : unit == 1e6 ? "M" : "K");
	}

	/** Header, price and chart. The header doubles as the handle for moving the card. */
	private final class Chart extends JComponent
	{
		private static final int HEADER = 44;
		private static final int LEFT = 58;
		private static final int RIGHT = 14;
		private static final int TOP = 104;
		private static final int BOTTOM = 24;

		private List<Price> points;
		private String message;
		private int mouse = -1;
		private double low;
		private double high;

		Chart()
		{
			MouseAdapter m = new MouseAdapter()
			{
				private Point from;

				@Override
				public void mousePressed(MouseEvent e)
				{
					from = e.getY() < HEADER ? e.getLocationOnScreen() : null;
				}

				@Override
				public void mouseDragged(MouseEvent e)
				{
					if (from != null)
					{
						Point to = e.getLocationOnScreen();
						PriceCard.this.setLocation(PriceCard.this.getX() + to.x - from.x, PriceCard.this.getY() + to.y - from.y);
						from = to;
					}
				}

				@Override
				public void mouseMoved(MouseEvent e)
				{
					setCursor(Cursor.getPredefinedCursor(e.getY() < HEADER ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR));
					mouse = e.getY() >= TOP - 8 && e.getX() >= LEFT - 6 ? e.getX() : -1;
					repaint();
				}

				@Override
				public void mouseExited(MouseEvent e)
				{
					mouse = -1;
					repaint();
				}
			};
			addMouseListener(m);
			addMouseMotionListener(m);
		}

		@Override
		public void doLayout()
		{
			close.setBounds(getWidth() - 34, 9, 25, 25);
		}

		void show(List<Price> p, String text)
		{
			points = p;
			message = text;
			repaint();
		}

		private double x(long time)
		{
			long span = HOURS[range] * 3600L;
			long start = System.currentTimeMillis() / 1000 - span;
			return LEFT + (getWidth() - LEFT - RIGHT) * Math.max(0, Math.min(1, (time - start) / (double) span));
		}

		private double y(double v)
		{
			return TOP + (getHeight() - TOP - BOTTOM) * (high - v) / (high - low);
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			if (theme != Theme.NATIVE)
			{
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			}
			int w = getWidth();
			boolean ready = message == null && points != null;
			Price at = ready && mouse >= 0 ? nearest() : null;

			g.setColor(theme.field);
			g.fillRect(0, 0, w, HEADER);
			g.setColor(theme.edge);
			g.drawLine(0, HEADER, w, HEADER);
			g.drawImage(host.icons().get(item), 6, 6, null);
			g.setFont(font(true));
			g.setColor(theme.head);
			g.drawString(ItemRows.fit(item.name, g.getFontMetrics(), w - 92), 50, 19);
			g.setFont(font(false));
			g.setColor(theme.dim);
			g.drawString(at != null ? time(at.time) : ready ? "Price history" : "", 50, 35);
			if (ready)
			{
				change(g, w - 42);
			}

			if (!ready)
			{
				String s = message == null ? "" : message;
				g.setColor(theme.dim);
				g.drawString(s, (w - g.getFontMetrics().stringWidth(s)) / 2, (getHeight() + HEADER) / 2);
				g.dispose();
				return;
			}
			// Without a hovered moment, these are the same numbers as in the bank
			stat(g, 0, at == null ? "GE price" : "Average price", at == null ? item.price : Math.round(at.value));
			if (item.amount() > 0)
			{
				double bottles = item.isPotion() ? (double) item.doses / item.perBottle : item.qty;
				stat(g, 1, at == null ? "Your stack" : "Your stack at this price", at == null ? item.value() : Math.round(at.value * bottles));
			}
			plot(g, at);
			g.dispose();
		}

		private void change(Graphics2D g, int right)
		{
			double first = points.get(0).value;
			double last = points.get(points.size() - 1).value;
			if (first <= 0)
			{
				return;
			}
			double percent = (last - first) / first * 100;
			String s = String.format(Locale.US, "%+.1f%% in %s", percent, RANGES[range]);
			g.setColor(percent < -0.05 ? theme.loss : percent > 0.05 ? theme.gain : theme.dim);
			g.drawString(s, right - g.getFontMetrics().stringWidth(s), 35);
		}

		private void stat(Graphics2D g, int column, String label, long v)
		{
			int cx = 10 + column * (getWidth() - 20) / 2;
			g.setFont(font(false));
			g.setColor(theme.dim);
			g.drawString(label, cx, HEADER + 18);
			g.setFont(font(true));
			g.setColor(column == 0 ? accent : theme.text);
			g.drawString(v > 0 ? Fmt.num(v) + " gp" : "none", cx, HEADER + 37);
		}

		private void plot(Graphics2D g, Price at)
		{
			int w = getWidth();
			int bottom = getHeight() - BOTTOM;
			low = Double.MAX_VALUE;
			high = 0;
			for (Price p : points)
			{
				low = Math.min(low, p.value);
				high = Math.max(high, p.value);
			}
			if (high - low < 2)
			{
				low = Math.max(0, low - 1);
				high = low + 2;
			}
			g.setColor(theme.slot);
			g.fillRect(LEFT, TOP - 6, w - LEFT - RIGHT + 4, bottom - TOP + 12);
			g.setFont(font(false));
			FontMetrics fm = g.getFontMetrics();
			for (int i = 0; i <= 2; i++)
			{
				double v = high - (high - low) * i / 2;
				int py = (int) Math.round(y(v));
				g.setColor(theme.edge);
				g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{2f, 4f}, 0));
				g.drawLine(LEFT, py, w - RIGHT, py);
				g.setColor(theme.dim);
				String s = axis(v, high - low);
				g.drawString(s, LEFT - 7 - fm.stringWidth(s), py + 4);
			}
			g.drawString(RANGES[range] + " ago", LEFT, bottom + 19);
			g.drawString("now", w - RIGHT - fm.stringWidth("now"), bottom + 19);
			String source = "OSRS Wiki prices";
			g.drawString(source, (LEFT + w - RIGHT - fm.stringWidth(source)) / 2, bottom + 19);

			Path2D line = new Path2D.Double();
			for (int i = 0; i < points.size(); i++)
			{
				Price p = points.get(i);
				if (i == 0)
				{
					line.moveTo(x(p.time), y(p.value));
				}
				else
				{
					line.lineTo(x(p.time), y(p.value));
				}
			}
			Price end = points.get(points.size() - 1);
			Path2D area = new Path2D.Double(line);
			area.lineTo(x(end.time), bottom + 6);
			area.lineTo(x(points.get(0).time), bottom + 6);
			area.closePath();
			g.setPaint(new GradientPaint(0, TOP, alpha(accent, 95), 0, bottom + 6, alpha(accent, 8)));
			g.fill(area);
			g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(accent);
			g.draw(line);
			if (at != null)
			{
				double px = x(at.time);
				g.setColor(theme.text);
				g.setStroke(new BasicStroke(1f));
				g.draw(new Line2D.Double(px, TOP - 6, px, bottom + 6));
			}
			Price marked = at == null ? end : at;
			marker(g, x(marked.time), y(marked.value));
		}

		private Price nearest()
		{
			Price best = points.get(0);
			for (Price p : points)
			{
				if (Math.abs(x(p.time) - mouse) < Math.abs(x(best.time) - mouse))
				{
					best = p;
				}
			}
			return best;
		}

		private String time(long seconds)
		{
			return Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault())
				.format(DateTimeFormatter.ofPattern(HOURS[range] > 24 ? "d MMM HH:mm" : "HH:mm", Locale.ENGLISH));
		}

		/** Diamond with an outline, so it stands out from the line. */
		private void marker(Graphics2D g, double px, double py)
		{
			Path2D d = new Path2D.Double();
			d.moveTo(px, py - 5);
			d.lineTo(px + 5, py);
			d.lineTo(px, py + 5);
			d.lineTo(px - 5, py);
			d.closePath();
			g.setColor(accent);
			g.fill(d);
			g.setColor(theme.slot);
			g.setStroke(new BasicStroke(1.2f));
			g.draw(d);
		}
	}

	private static Color alpha(Color c, int a)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
	}
}

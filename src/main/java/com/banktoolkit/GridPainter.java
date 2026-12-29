package com.banktoolkit;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.runelite.client.ui.FontManager;

/** Lays out and draws the eight column bank grid, on screen and into PNG files. */
final class GridPainter
{
	static final int COLUMNS = 8;
	private static final Font PLAIN = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

	/** Game order: main tab first, then the numbered tabs, then the potion storage. */
	private static final int[] VIEW_ORDER = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, BankItem.POTION_TAB};

	/** Price written under each item. */
	enum Prices
	{
		OFF("No prices"), EACH("Item price"), STACK("Stack value");

		private final String label;

		Prices(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	static final class Section
	{
		final String title;
		final long value;
		final List<BankItem> cells;

		Section(String title, long value, List<BankItem> cells)
		{
			this.title = title;
			this.value = value;
			this.cells = cells;
		}
	}

	private static final class Cell
	{
		final BankItem item;
		final Rectangle box;

		Cell(BankItem item, Rectangle box)
		{
			this.item = item;
			this.box = box;
		}
	}

	private final Function<BankItem, BufferedImage> icons;
	private List<Section> sections = new ArrayList<>();
	private final List<Cell> cells = new ArrayList<>();
	private final List<Integer> titleY = new ArrayList<>();
	private int width;
	Theme theme = Theme.NATIVE;
	int scale = 1;
	Prices prices = Prices.OFF;

	GridPainter(Function<BankItem, BufferedImage> icons)
	{
		this.icons = icons;
	}

	/**
	 * Groups items for drawing.
	 *
	 * @param tab one tab, or -1 for every tab
	 */
	static List<Section> sections(List<BankItem> items, ItemSort sort, int tab)
	{
		List<Section> out = new ArrayList<>();
		if (sort != ItemSort.BANK)
		{
			if (!items.isEmpty())
			{
				out.add(new Section(sort.toString(), BankState.value(items), items));
			}
			return out;
		}
		for (int t : VIEW_ORDER)
		{
			List<BankItem> in = new ArrayList<>();
			for (BankItem i : items)
			{
				if (i.tab == t)
				{
					in.add(i);
				}
			}
			if (!in.isEmpty() && (tab < 0 || tab == t))
			{
				out.add(new Section(Exporter.tabName(t), BankState.value(in), in));
			}
		}
		return out;
	}

	void setSections(List<Section> sections)
	{
		this.sections = sections;
	}

	Font font()
	{
		return theme == Theme.NATIVE ? FontManager.getRunescapeSmallFont() : PLAIN;
	}

	private int cellHeight()
	{
		return 42 * scale + (prices != Prices.OFF ? 14 : 0);
	}

	Dimension layout(int width)
	{
		this.width = width;
		cells.clear();
		titleY.clear();
		int y = 0;
		for (Section s : sections)
		{
			titleY.add(y);
			y += 24;
			int h = cellHeight();
			for (int i = 0; i < s.cells.size(); i++)
			{
				int c = i % COLUMNS;
				int x = width * c / COLUMNS;
				cells.add(new Cell(s.cells.get(i), new Rectangle(x, y + i / COLUMNS * h, width * (c + 1) / COLUMNS - x, h)));
			}
			y += (s.cells.size() + COLUMNS - 1) / COLUMNS * h + 8;
		}
		return new Dimension(width, y);
	}

	BankItem at(int x, int y)
	{
		for (Cell c : cells)
		{
			if (c.box.contains(x, y))
			{
				return c.item.type == BankItem.FILLER ? null : c.item;
			}
		}
		return null;
	}

	Rectangle boxOf(BankItem item)
	{
		for (Cell c : cells)
		{
			if (c.item == item)
			{
				return c.box;
			}
		}
		return null;
	}

	void paint(Graphics2D g, Rectangle clip, BankItem hover)
	{
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		if (theme != Theme.NATIVE)
		{
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		}
		g.setFont(font());
		FontMetrics fm = g.getFontMetrics();
		int n = 0;
		for (Section s : sections)
		{
			int y = titleY.get(n++);
			g.setColor(theme.edge);
			g.drawLine(0, y, width, y);
			g.setColor(theme.dim);
			g.drawString(s.title, 2, y + 17);
			String v = Fmt.num(s.value) + " gp";
			g.drawString(v, width - fm.stringWidth(v) - 2, y + 17);
		}
		for (Cell c : cells)
		{
			if (clip == null || clip.intersects(c.box))
			{
				paintCell(g, fm, c.item, c.box, c.item == hover);
			}
		}
	}

	private void paintCell(Graphics2D g, FontMetrics fm, BankItem i, Rectangle b, boolean hover)
	{
		if (i.type == BankItem.FILLER)
		{
			g.setColor(theme.edge);
			g.drawRect(b.x + b.width / 2 - 12, b.y + 21 * scale - 10, 24, 24);
			return;
		}
		if (hover)
		{
			g.setColor(theme.hover);
			g.fillRect(b.x + 1, b.y, b.width - 2, b.height);
		}
		int w = 36 * scale;
		int h = 32 * scale;
		int x = b.x + (b.width - w) / 2;
		int y = b.y + 7 * scale;
		BufferedImage img = icons.apply(i);
		if (img != null)
		{
			Composite old = g.getComposite();
			if (i.type == BankItem.PLACEHOLDER)
			{
				g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.4f));
			}
			g.drawImage(img, x, y, w, h, null);
			g.setComposite(old);
		}
		if (i.type == BankItem.PLACEHOLDER || i.qty > 1 || i.isPotion() && i.qty == 0)
		{
			Color c = i.type == BankItem.PLACEHOLDER ? theme.dim : i.qty >= 10_000_000 ? theme.qtyM : i.qty >= 100_000 ? theme.qtyK : theme.qty;
			outlined(g, i.isPotion() && i.qty == 0 ? "<1" : Fmt.gameQty(i.qty), Math.max(b.x + 1, x - 5), b.y + 11, c);
		}
		if (prices != Prices.OFF)
		{
			String p = i.price > 0 ? Fmt.shortNum(prices == Prices.STACK ? i.value() : i.price) : "–";
			g.setColor(theme.dim);
			g.drawString(p, b.x + (b.width - fm.stringWidth(p)) / 2, b.y + b.height - 3);
		}
	}

	private void outlined(Graphics2D g, String s, int x, int y, Color c)
	{
		g.setColor(theme.shadow);
		g.drawString(s, x + 1, y + 1);
		if (theme != Theme.NATIVE)
		{
			g.drawString(s, x - 1, y);
			g.drawString(s, x, y - 1);
		}
		g.setColor(c);
		g.drawString(s, x, y);
	}
}

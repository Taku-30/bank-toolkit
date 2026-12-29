package com.banktoolkit;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;
import javax.swing.JComponent;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;

/** The bank grid as a scrollable component. */
final class BankGrid extends JComponent implements Scrollable
{
	final GridPainter painter;
	private final ToLongFunction<BankItem> deposited;
	private BankItem hover;
	private int laidOutWidth = -1;

	BankGrid(BankHost host, ToLongFunction<BankItem> deposited)
	{
		Icons icons = host.icons();
		this.painter = new GridPainter(icons::get);
		this.deposited = deposited;
		icons.onLoaded(this::repaint);
		MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				hover(painter.at(e.getX(), e.getY()));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover(null);
			}

			@Override
			public void mousePressed(MouseEvent e)
			{
				BankItem i = painter.at(e.getX(), e.getY());
				if (i != null && SwingUtilities.isRightMouseButton(e))
				{
					ItemMenu.show(i, host, BankGrid.this, e.getX(), e.getY());
				}
				else if (i != null && SwingUtilities.isLeftMouseButton(e))
				{
					ItemMenu.openWiki(i);
				}
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
	}

	void show(List<GridPainter.Section> sections)
	{
		painter.setSections(sections);
		hover = null;
		laidOutWidth = -1;
		revalidate();
		repaint();
	}

	private void hover(BankItem i)
	{
		if (i != hover)
		{
			hover = i;
			repaint();
		}
	}

	private int targetWidth()
	{
		int w = getParent() != null ? getParent().getWidth() : getWidth();
		return w > 0 ? w : 464;
	}

	@Override
	public Dimension getPreferredSize()
	{
		int w = targetWidth();
		laidOutWidth = w;
		return painter.layout(w);
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		if (laidOutWidth != getWidth())
		{
			laidOutWidth = getWidth();
			painter.layout(laidOutWidth);
		}
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setColor(painter.theme.slot);
		g2.fillRect(0, 0, getWidth(), getHeight());
		// Scrolling or new data can move another item under a still mouse
		Point mouse = getMousePosition();
		if (mouse != null)
		{
			hover = painter.at(mouse.x, mouse.y);
		}
		painter.paint(g2, g.getClipBounds(), hover);
		if (hover != null)
		{
			paintInfo(g2);
		}
		g2.dispose();
	}

	private List<String> info(BankItem i)
	{
		List<String> out = new ArrayList<>();
		out.add(i.name);
		out.add("Quantity: " + (i.isReal() ? Fmt.num(i.qty) : "0 (placeholder)"));
		if (i.isPotion())
		{
			int rest = i.doses % i.perBottle;
			out.add("Doses: " + Fmt.num(i.doses) + (rest == 0 ? "" : " (" + rest + " left over)"));
		}
		out.add("GE price: " + (i.price > 0 ? Fmt.num(i.price) + " gp" : "none"));
		if (i.price > 0 && (i.qty > 1 || i.isPotion()))
		{
			out.add("Stack value: " + Fmt.num(i.value()) + " gp");
		}
		if (i.alch > 0)
		{
			out.add("High alch: " + Fmt.num(i.alch) + " gp");
		}
		long t = deposited.applyAsLong(i);
		if (t > 0)
		{
			out.add("Last deposited: " + Fmt.dateTime(t));
		}
		return out;
	}

	/** Drawn by the grid itself, so it appears at once and does not depend on Swing's tooltip rules. */
	private void paintInfo(Graphics2D g)
	{
		Rectangle cell = painter.boxOf(hover);
		if (cell == null)
		{
			return;
		}
		Theme t = painter.theme;
		List<String> lines = info(hover);
		Font bold = new Font(Font.SANS_SERIF, Font.BOLD, 13);
		Font plain = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
		int w = 0;
		for (int n = 0; n < lines.size(); n++)
		{
			w = Math.max(w, g.getFontMetrics(n == 0 ? bold : plain).stringWidth(lines.get(n)));
		}
		w += 18;
		int h = lines.size() * 17 + 11;
		Rectangle view = getVisibleRect();
		int x = Math.max(view.x + 2, Math.min(cell.x + cell.width / 2 - w / 2, view.x + view.width - w - 3));
		int y = cell.y + cell.height + 4;
		if (y + h > view.y + view.height)
		{
			y = Math.max(view.y + 2, cell.y - h - 4);
		}
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(t.field);
		g.fillRect(x, y, w, h);
		g.setColor(t.head);
		g.drawRect(x, y, w, h);
		for (int n = 0; n < lines.size(); n++)
		{
			g.setFont(n == 0 ? bold : plain);
			g.setColor(n == 0 ? t.head : t.text);
			g.drawString(lines.get(n), x + 9, y + 18 + n * 17);
		}
	}

	@Override
	public Dimension getPreferredScrollableViewportSize()
	{
		return new Dimension(480, 460);
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction)
	{
		return 42 * painter.scale;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction)
	{
		return r.height;
	}

	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight()
	{
		return getParent() != null && getPreferredSize().height < getParent().getHeight();
	}
}

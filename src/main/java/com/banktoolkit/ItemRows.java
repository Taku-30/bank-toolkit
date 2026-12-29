package com.banktoolkit;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.AbstractListModel;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

/** Fast two-line item list: icon, name, amount and a value. */
final class ItemRows extends JList<ItemRows.Row>
{
	private static final int HEIGHT = 42;

	static final class Row
	{
		final BankItem item;
		final String left;
		final String right;
		final Color leftColor;

		Row(BankItem item, String left, String right, Color leftColor)
		{
			this.item = item;
			this.left = left;
			this.right = right;
			this.leftColor = leftColor;
		}
	}

	private int hover = -1;
	private Color rowColor;
	private Color hoverColor;
	private Color textColor;
	private Color dimColor;

	ItemRows(BankHost host)
	{
		Icons icons = host.icons();
		setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		setFixedCellHeight(HEIGHT);
		// A fixed width keeps Swing from measuring every row
		setFixedCellWidth(100);
		setCellRenderer(new Renderer(icons));
		icons.onLoaded(this::repaint);
		MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				hover(rowAt(e));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover(-1);
			}

			@Override
			public void mousePressed(MouseEvent e)
			{
				int i = rowAt(e);
				if (i < 0)
				{
					return;
				}
				BankItem item = getModel().getElementAt(i).item;
				if (SwingUtilities.isRightMouseButton(e))
				{
					ItemMenu.show(item, host, ItemRows.this, e.getX(), e.getY());
				}
				else if (SwingUtilities.isLeftMouseButton(e))
				{
					ItemMenu.openWiki(item);
				}
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
	}

	void colors(Color back, Color row, Color hoverRow, Color text, Color dim)
	{
		setBackground(back);
		rowColor = row;
		hoverColor = hoverRow;
		textColor = text;
		dimColor = dim;
	}

	void show(List<Row> rows)
	{
		hover = -1;
		setModel(new AbstractListModel<Row>()
		{
			@Override
			public int getSize()
			{
				return rows.size();
			}

			@Override
			public Row getElementAt(int index)
			{
				return rows.get(index);
			}
		});
	}

	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return true;
	}

	@Override
	public String getToolTipText(MouseEvent e)
	{
		int i = rowAt(e);
		return i < 0 ? null : getModel().getElementAt(i).item.name;
	}

	private int rowAt(MouseEvent e)
	{
		int i = e.getY() / HEIGHT;
		return i < getModel().getSize() ? i : -1;
	}

	private void hover(int i)
	{
		if (i != hover)
		{
			hover = i;
			repaint();
		}
	}

	private final class Renderer extends JComponent implements ListCellRenderer<Row>
	{
		private final Icons icons;
		private Row row;
		private boolean over;

		Renderer(Icons icons)
		{
			this.icons = icons;
			setPreferredSize(new Dimension(100, HEIGHT));
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends Row> list, Row value, int index, boolean selected, boolean focus)
		{
			row = value;
			over = index == hover;
			return this;
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0;
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			int w = getWidth();
			g.setColor(over ? hoverColor : rowColor);
			g.fillRect(0, 0, w, HEIGHT - 3);
			BufferedImage img = icons.get(row.item);
			g.drawImage(img, 3, 3, null);
			g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
			FontMetrics fm = g.getFontMetrics();
			g.setColor(textColor);
			g.drawString(fit(row.item.name, fm, w - 52), 46, 16);
			g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
			fm = g.getFontMetrics();
			g.setColor(row.leftColor);
			g.drawString(row.left, 46, 32);
			g.setColor(dimColor);
			g.drawString(row.right, w - 6 - fm.stringWidth(row.right), 32);
		}
	}

	static String fit(String s, FontMetrics fm, int width)
	{
		if (fm.stringWidth(s) <= width)
		{
			return s;
		}
		int n = s.length();
		while (n > 0 && fm.stringWidth(s.substring(0, n) + "…") > width)
		{
			n--;
		}
		return s.substring(0, n) + "…";
	}
}

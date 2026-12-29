package com.banktoolkit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JButton;

/** Button that follows the window's own theme instead of RuneLite's look and feel. */
class FlatButton extends JButton
{
	private Theme theme = Theme.NATIVE;
	private boolean on;
	private boolean menu;

	FlatButton(String text)
	{
		super(text);
		setContentAreaFilled(false);
		setBorderPainted(false);
		setFocusPainted(false);
		setOpaque(false);
		setRolloverEnabled(true);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
	}

	void asMenu()
	{
		menu = true;
	}

	void theme(Theme t)
	{
		theme = t;
		repaint();
	}

	void setOn(boolean value)
	{
		on = value;
		repaint();
	}

	@Override
	public Dimension getPreferredSize()
	{
		if (getFont() == null)
		{
			return super.getPreferredSize();
		}
		return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + (menu ? 38 : 22), 28);
	}

	@Override
	public Dimension getMinimumSize()
	{
		return getPreferredSize();
	}

	@Override
	protected void paintComponent(Graphics g0)
	{
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(on || getModel().isRollover() && isEnabled() ? theme.hover : theme.field);
		g.fillRect(0, 0, getWidth(), getHeight());
		g.setColor(isFocusOwner() ? theme.head : theme.edge);
		g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
		Color text = on ? theme.head : theme.text;
		g.setColor(isEnabled() ? text : theme.edge);
		g.setFont(getFont());
		FontMetrics fm = g.getFontMetrics();
		int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
		int w = fm.stringWidth(getText());
		g.drawString(getText(), menu ? 11 : (getWidth() - w) / 2, y);
		if (menu)
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setStroke(new BasicStroke(1.5f));
			int x = getWidth() - 17;
			int m = getHeight() / 2;
			g.drawPolyline(new int[]{x, x + 4, x + 8}, new int[]{m - 2, m + 2, m - 2}, 3);
		}
		g.dispose();
	}
}

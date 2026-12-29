package com.banktoolkit;

import java.awt.Color;

enum Theme
{
	NATIVE("Old School", "native", 0x494034, 0x3e3529, 0x6f6451, 0xff981f, 0xffb95e, 0xc9b99c, 0x2b251d, 0x5c5142, 0xffff00, 0xffffff, 0x00ff80, 0x000000, 0x7ddc7d, 0xff8a75),
	DARK("Dark", "dark", 0x23262c, 0x23262c, 0x3a3f48, 0xf0f1f3, 0xdfe2e7, 0xa2a8b3, 0x191b20, 0x323740, 0xffe45c, 0xffffff, 0x4ee79a, 0x000000, 0x5fd38a, 0xff8a80),
	BLACK("Black", "black", 0x000000, 0x000000, 0x2a2a2a, 0xffffff, 0xe6e6e6, 0xa0a0a0, 0x0d0d0d, 0x1c1c1c, 0xffe45c, 0xffffff, 0x4ee79a, 0x000000, 0x5fd38a, 0xff8a80),
	LIGHT("Light", "light", 0xffffff, 0xffffff, 0xcfd2d7, 0x1c1e22, 0x2a2d33, 0x5d636e, 0xf0f1f3, 0xe2e6ec, 0x6b4e00, 0x1c1e22, 0x006b3c, 0xffffff, 0x1b7a3d, 0xb3261e);

	private final String label;
	final String key;
	final Color panel;
	final Color slot;
	final Color edge;
	final Color head;
	final Color text;
	final Color dim;
	final Color field;
	final Color hover;
	final Color qty;
	final Color qtyK;
	final Color qtyM;
	final Color shadow;
	final Color gain;
	final Color loss;

	Theme(String label, String key, int... c)
	{
		this.label = label;
		this.key = key;
		panel = new Color(c[0]);
		slot = new Color(c[1]);
		edge = new Color(c[2]);
		head = new Color(c[3]);
		text = new Color(c[4]);
		dim = new Color(c[5]);
		field = new Color(c[6]);
		hover = new Color(c[7]);
		qty = new Color(c[8]);
		qtyK = new Color(c[9]);
		qtyM = new Color(c[10]);
		shadow = new Color(c[11]);
		gain = new Color(c[12]);
		loss = new Color(c[13]);
	}

	@Override
	public String toString()
	{
		return label;
	}
}

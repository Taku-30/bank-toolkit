package com.banktoolkit;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;

/** Themed replacement for a combo box. */
final class Dropdown<T> extends FlatButton
{
	private final Function<T, String> label;
	private T value;

	Dropdown(Supplier<List<T>> options, T first, Function<T, String> label, Consumer<T> onPick)
	{
		super(label.apply(first));
		this.label = label;
		this.value = first;
		asMenu();
		addActionListener(e ->
		{
			JPopupMenu menu = new JPopupMenu();
			for (T o : options.get())
			{
				JRadioButtonMenuItem item = new JRadioButtonMenuItem(label.apply(o), o == value);
				item.addActionListener(x ->
				{
					set(o);
					onPick.accept(o);
				});
				menu.add(item);
			}
			menu.show(this, 0, getHeight());
		});
	}

	T get()
	{
		return value;
	}

	void set(T v)
	{
		value = v;
		setText(label.apply(v));
		revalidate();
	}
}

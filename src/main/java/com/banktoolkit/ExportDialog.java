package com.banktoolkit;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.runelite.client.ui.ColorScheme;

/** Export choices with a live preview. */
final class ExportDialog extends JDialog
{
	private static final int PREVIEW_LINES = 150;

	private final BankHost host;
	private final Exporter exporter;
	private final ExportSettings s;
	private final BankState state;
	private final AccountData data;
	private final String search;
	private final Consumer<ExportSettings> onChange;
	private final BiConsumer<byte[], String> saver;

	private final JPanel opts = new JPanel();
	private final JTextArea text = new JTextArea();
	private final JLabel picture = new JLabel("", SwingConstants.CENTER);
	private final CardLayout previewCards = new CardLayout();
	private final JPanel preview = new JPanel(previewCards);
	private final JLabel summary = new JLabel();
	private final JLabel message = new JLabel(" ");
	private final JButton copy = new JButton("Copy to clipboard");
	private final JButton save = new JButton("Save file");
	private final Timer delay = new Timer(200, e -> update());
	private final JPanel htmlOpts = column();
	private final JPanel themeRow = new JPanel(new BorderLayout(6, 0));
	private final JPanel txtOpts = column();
	private final JPanel csvOpts = column();
	private final JPanel tabOpts = new JPanel(new GridLayout(0, 2));
	private final JPanel fieldOpts = column();
	private final JCheckBox group = new JCheckBox("Group by tab");
	private int previewRun;

	ExportDialog(Window owner, BankHost host, Exporter exporter, ExportSettings s, BankState state, String search,
		String autoFolder, Consumer<ExportSettings> onChange, BiConsumer<byte[], String> saver)
	{
		super(owner, "Export", ModalityType.MODELESS);
		this.host = host;
		this.exporter = exporter;
		this.s = s;
		this.state = state;
		this.data = host.data();
		this.search = search == null ? "" : search.trim();
		this.onChange = onChange;
		this.saver = saver;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		delay.setRepeats(false);
		if (this.search.isEmpty() && s.scope == ExportSettings.Scope.SEARCH)
		{
			s.scope = ExportSettings.Scope.ALL;
		}

		opts.setLayout(new BoxLayout(opts, BoxLayout.Y_AXIS));
		opts.setBorder(BorderFactory.createEmptyBorder(8, 12, 12, 12));
		buildFormat();
		buildContent();
		buildFields();
		buildFile(autoFolder);

		text.setEditable(false);
		text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
		text.setTabSize(12);
		text.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		text.setForeground(Color.WHITE);
		preview.add(new JScrollPane(text), "text");
		preview.add(new JScrollPane(picture), "picture");
		picture.setVerticalAlignment(SwingConstants.TOP);
		summary.setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
		JPanel right = new JPanel(new BorderLayout());
		right.add(summary, BorderLayout.NORTH);
		right.add(preview, BorderLayout.CENTER);

		JPanel foot = new JPanel(new BorderLayout());
		foot.setBorder(BorderFactory.createEmptyBorder(4, 12, 6, 6));
		JPanel act = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
		act.add(copy);
		act.add(save);
		foot.add(message, BorderLayout.CENTER);
		foot.add(act, BorderLayout.EAST);
		copy.addActionListener(e -> produce(b ->
		{
			ItemMenu.copy(new String(b, StandardCharsets.UTF_8));
			message.setText("Copied to clipboard.");
		}));
		save.addActionListener(e -> produce(b -> saver.accept(b, s.fullName())));
		getRootPane().setDefaultButton(save);

		JScrollPane left = new JScrollPane(opts);
		left.setBorder(null);
		left.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		left.getVerticalScrollBar().setUnitIncrement(16);
		left.setPreferredSize(new Dimension(340, 560));
		JPanel all = new JPanel(new BorderLayout());
		all.add(left, BorderLayout.WEST);
		all.add(right, BorderLayout.CENTER);
		all.add(foot, BorderLayout.SOUTH);
		setContentPane(all);
		setSize(900, 660);
		setMinimumSize(new Dimension(700, 420));
		setLocationRelativeTo(owner);
		update();
	}

	void message(String s)
	{
		message.setText(s);
		message.setToolTipText(s);
	}

	private static JPanel column()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		return p;
	}

	private static void put(JPanel to, JComponent c)
	{
		c.setAlignmentX(Component.LEFT_ALIGNMENT);
		if (!(c.getLayout() instanceof BoxLayout))
		{
			c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
		}
		to.add(c);
	}

	private void heading(JPanel to, String t)
	{
		JLabel l = new JLabel(t);
		l.setForeground(ColorScheme.BRAND_ORANGE);
		l.setBorder(BorderFactory.createEmptyBorder(12, 0, 4, 0));
		put(to, l);
	}

	private static JPanel labeled(JPanel row, String label, JComponent c)
	{
		JLabel l = new JLabel(label);
		l.setLabelFor(c);
		l.setPreferredSize(new Dimension(105, 24));
		row.add(l, BorderLayout.WEST);
		row.add(c, BorderLayout.CENTER);
		row.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		return row;
	}

	private static JPanel labeled(String label, JComponent c)
	{
		return labeled(new JPanel(new BorderLayout(6, 0)), label, c);
	}

	private JCheckBox check(String label, boolean on, Consumer<Boolean> set)
	{
		JCheckBox c = new JCheckBox(label, on);
		wire(c, set);
		return c;
	}

	private void wire(JCheckBox c, Consumer<Boolean> set)
	{
		c.addActionListener(e ->
		{
			set.accept(c.isSelected());
			changed();
		});
	}

	private <T> JComboBox<T> combo(T[] values, T now, Consumer<T> set)
	{
		JComboBox<T> c = new JComboBox<>(values);
		c.setSelectedItem(now);
		c.addActionListener(e ->
		{
			set.accept(c.getItemAt(c.getSelectedIndex()));
			changed();
		});
		return c;
	}

	private JTextField field(String now, Consumer<String> set)
	{
		JTextField f = new JTextField(now);
		f.getDocument().addDocumentListener(BankPanel.onEdit(() ->
		{
			set.accept(f.getText());
			changed();
		}));
		return f;
	}

	private void buildFormat()
	{
		heading(opts, "Format");
		put(opts, combo(ExportSettings.Format.values(), s.format, v -> s.format = v));
		put(opts, labeled(themeRow, "Theme", combo(Theme.values(), s.theme, v -> s.theme = v)));
		JCheckBox embed = check("Embed icons (works offline)", s.embedIcons, v -> s.embedIcons = v);
		embed.setToolTipText("When off, the browser loads icons from static.runelite.net, which sees the IP address of whoever opens the file.");
		put(htmlOpts, embed);
		JCheckBox live = check("Load new prices when the file is opened", s.livePrices, v -> s.livePrices = v);
		live.setToolTipText("When on, the browser loads prices from prices.runescape.wiki, which sees the IP address of whoever opens the file.");
		put(htmlOpts, live);
		put(opts, htmlOpts);
		put(txtOpts, labeled("Style", combo(new String[]{"Same as Bank Memory", "Readable table"},
			s.bankMemoryStyle ? "Same as Bank Memory" : "Readable table", v -> s.bankMemoryStyle = v.startsWith("Same"))));
		put(opts, txtOpts);
		put(csvOpts, labeled("Separator", combo(ExportSettings.Delimiter.values(), s.delimiter, v -> s.delimiter = v)));
		put(opts, csvOpts);
		group.setSelected(s.group);
		wire(group, v -> s.group = v);
		put(opts, group);
	}

	private void buildContent()
	{
		heading(opts, "What to export");
		Map<ExportSettings.Scope, String> names = new EnumMap<>(ExportSettings.Scope.class);
		names.put(ExportSettings.Scope.ALL, "Whole bank");
		names.put(ExportSettings.Scope.SEARCH, search.isEmpty() ? "Search results (search is empty)" : "Search results: \"" + search + "\"");
		names.put(ExportSettings.Scope.TABS, "Selected tabs");
		ButtonGroup g = new ButtonGroup();
		names.forEach((k, label) ->
		{
			JRadioButton b = new JRadioButton(label, s.scope == k);
			b.setEnabled(k != ExportSettings.Scope.SEARCH || !search.isEmpty());
			b.addActionListener(e ->
			{
				s.scope = k;
				changed();
			});
			g.add(b);
			put(opts, b);
		});
		tabOpts.setBorder(BorderFactory.createEmptyBorder(0, 20, 0, 0));
		for (int t : Exporter.TAB_ORDER)
		{
			tabOpts.add(check(Exporter.tabName(t), s.tabs.contains(t), v ->
			{
				if (v)
				{
					s.tabs.add(t);
				}
				else
				{
					s.tabs.remove(t);
				}
			}));
		}
		put(opts, tabOpts);
		put(opts, check("Include placeholders and bank fillers", s.placeholders, v -> s.placeholders = v));
		put(opts, check("Tradeable items only", s.tradeableOnly, v -> s.tradeableOnly = v));
		put(opts, labeled("Min. stack value", field(s.minValue > 0 ? String.valueOf(s.minValue) : "", v ->
		{
			String n = v.replaceAll("\\D", "");
			s.minValue = n.isEmpty() || n.length() > 15 ? 0 : Long.parseLong(n);
		})));
		heading(opts, "Sort by");
		put(opts, combo(ItemSort.values(), s.sort, v -> s.sort = v));
	}

	private void buildFields()
	{
		heading(fieldOpts, "Columns");
		JPanel grid = new JPanel(new GridLayout(0, 2));
		for (ExportSettings.Field f : ExportSettings.Field.values())
		{
			grid.add(check(f.label, s.fields.contains(f), v ->
			{
				if (v)
				{
					s.fields.add(f);
				}
				else
				{
					s.fields.remove(f);
				}
			}));
		}
		put(fieldOpts, grid);
		put(opts, fieldOpts);
	}

	private void buildFile(String autoFolder)
	{
		heading(opts, "File");
		put(opts, labeled("Name", field(s.fileName, v -> s.fileName = v)));
		put(opts, check("Add date to name", s.dateInName, v -> s.dateInName = v));
		heading(opts, "Automatic export");
		put(opts, check("Export with these settings when the bank closes", s.autoExport, v -> s.autoExport = v));
		JButton path = new JButton("Copy folder path");
		path.setToolTipText(autoFolder);
		path.addActionListener(e ->
		{
			ItemMenu.copy(autoFolder);
			message("Copied: " + autoFolder);
		});
		put(opts, path);
		opts.add(Box.createVerticalGlue());
	}

	private void changed()
	{
		message(" ");
		onChange.accept(s);
		delay.restart();
	}

	private void update()
	{
		boolean picture = s.format == ExportSettings.Format.HTML || s.format == ExportSettings.Format.PNG;
		themeRow.setVisible(picture);
		htmlOpts.setVisible(s.format == ExportSettings.Format.HTML);
		txtOpts.setVisible(s.format == ExportSettings.Format.TXT);
		csvOpts.setVisible(s.format == ExportSettings.Format.CSV);
		group.setVisible(s.format == ExportSettings.Format.JSON || s.format == ExportSettings.Format.TXT && !s.bankMemoryStyle);
		tabOpts.setVisible(s.scope == ExportSettings.Scope.TABS);
		fieldOpts.setVisible(!s.fixedFields());
		opts.revalidate();

		List<BankItem> items = s.select(state, data, search);
		boolean ok = !items.isEmpty() && (s.fixedFields() || !s.fields.isEmpty());
		save.setEnabled(ok);
		copy.setEnabled(ok && s.format != ExportSettings.Format.PNG);
		summary.setText(ok ? s.fullName() + ", " + Fmt.count(items.size(), picture ? "slot" : "row")
			: items.isEmpty() ? "No items match these settings." : "Choose at least one column.");
		int run = ++previewRun;
		if (!ok)
		{
			text.setText("");
			previewCards.show(preview, "text");
			return;
		}
		if (picture)
		{
			// The same drawing works as a preview for both picture-like formats
			ExportSettings copy = new ExportSettings();
			copy.format = ExportSettings.Format.PNG;
			copy.theme = s.theme;
			copy.sort = s.sort;
			host.loadIcons(Exporter.needIcons(items, copy), icons ->
			{
				try
				{
					byte[] png = Exporter.picture(items, copy, icons);
					SwingUtilities.invokeLater(() ->
					{
						if (run == previewRun)
						{
							this.picture.setIcon(new ImageIcon(png));
							previewCards.show(preview, "picture");
						}
					});
				}
				catch (IOException ex)
				{
					SwingUtilities.invokeLater(() -> message("Preview failed: " + ex.getMessage()));
				}
			});
			return;
		}
		try
		{
			String[] lines = exporter.text(items, s, data, state.time, Collections.emptyMap()).split("\n", -1);
			StringBuilder b = new StringBuilder();
			for (int i = 0; i < Math.min(lines.length, PREVIEW_LINES); i++)
			{
				b.append(lines[i]).append('\n');
			}
			if (lines.length > PREVIEW_LINES)
			{
				b.append("… and ").append(lines.length - PREVIEW_LINES).append(" more rows");
			}
			text.setText(b.toString());
			text.setCaretPosition(0);
			previewCards.show(preview, "text");
		}
		catch (IOException ex)
		{
			message("Preview failed: " + ex.getMessage());
		}
	}

	private void produce(Consumer<byte[]> then)
	{
		delay.stop();
		update();
		if (!save.isEnabled())
		{
			return;
		}
		message("Creating…");
		build(host, exporter, s, state, data, search, then, m -> message("Export failed: " + m));
	}

	/** Builds the file in the background, then calls back on the Swing thread. */
	static void build(BankHost host, Exporter exporter, ExportSettings s, BankState state, AccountData data, String search,
		Consumer<byte[]> then, Consumer<String> failed)
	{
		List<BankItem> items = s.select(state, data, search);
		host.loadIcons(Exporter.needIcons(items, s), (Map<Integer, BufferedImage> icons) ->
		{
			try
			{
				byte[] out;
				if (s.format == ExportSettings.Format.PNG)
				{
					out = Exporter.picture(items, s, icons);
				}
				else
				{
					// Excel needs the mark to read ä and ö from a CSV file
					String mark = s.format == ExportSettings.Format.CSV ? "\ufeff" : "";
					out = (mark + exporter.text(items, s, data, state.time, icons)).getBytes(StandardCharsets.UTF_8);
				}
				SwingUtilities.invokeLater(() -> then.accept(out));
			}
			catch (IOException | RuntimeException ex)
			{
				SwingUtilities.invokeLater(() -> failed.accept(String.valueOf(ex.getMessage())));
			}
		});
	}
}

package com.banktoolkit;

import java.awt.Component;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.Map;
import java.util.function.Consumer;

/** What the user interface needs from the plugin. Called on the Swing thread. */
interface BankHost
{
	/** Data of the account being shown, or null when nothing is saved yet. */
	AccountData data();

	/** Bank as it was when this login began, or null. */
	BankState sessionStart();

	Icons icons();

	void saveSnapshot(String name);

	void deleteSnapshot(AccountData.Snapshot snapshot);

	/** Deletes the shown account's bank, snapshots and value history. Exported files stay. */
	void deleteAccountData();

	void openWindow();

	void openExport(BankState state, String search, Component from);

	/** Whether the user has turned on price charts, which contact a third-party server. */
	boolean priceChartOn();

	/** Shows the item's price chart on top of the window the component is in. */
	void openPriceCard(BankItem item, Component from, Point click);

	/** Collects finished icons by item id and hands them over on a background thread. */
	void loadIcons(Collection<BankItem> items, Consumer<Map<Integer, BufferedImage>> done);

	String getPref(String key, String fallback);

	/** Redraws every view after a display setting changed. */
	void viewChanged();

	void setPref(String key, String value);
}

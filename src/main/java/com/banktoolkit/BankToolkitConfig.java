package com.banktoolkit;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(BankToolkitConfig.GROUP)
public interface BankToolkitConfig extends Config
{
	String GROUP = "bank-toolkit";
	String PRICE_CHART = "priceHistory";

	@ConfigSection(
		name = "Privacy",
		description = "When the plugin connects to the internet",
		position = 0
	)
	String PRIVACY = "privacy";

	@ConfigItem(
		keyName = PRICE_CHART,
		name = "Price chart in plugin",
		description = "<html>Lets you open an item's price history on top of RuneLite.<br><br>"
			+ "The prices come from the OSRS Wiki's service at prices.runescape.wiki, a third-party server<br>"
			+ "that is not controlled or verified by the RuneLite developers.<br>"
			+ "It sees your IP address, because that is where it sends its reply, and which item you look up.<br>"
			+ "Your bank and account are never sent.<br><br>"
			+ "When off, the plugin makes no connections of its own.<br>"
			+ "You can still open an item's price page in your browser.</html>",
		warning = "When enabled, this feature submits your IP address to a 3rd-party server (prices.runescape.wiki) "
			+ "not controlled or verified by the RuneLite developers.",
		section = PRIVACY,
		position = 0
	)
	default boolean priceChart()
	{
		return false;
	}
}

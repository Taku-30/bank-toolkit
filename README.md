# Bank Toolkit

**Your real bank, in its own window.** Bank Toolkit shows your tabs, item order, placeholders and potion storage just as they are in the game, even when you're nowhere near a bank. Keep the window open on a second screen while you play, and search, compare or export your bank whenever you like.

![Bank Toolkit window showing a whole bank, tab by tab](docs/bank-window.png)

*Bank and tab values are hidden in this picture.*

## What makes it different

- **It's your actual bank, not a list.** Items stay in the same tabs and in the same order as in the game, eight to a row, with placeholders and bank fillers in place. There is nothing to set up or arrange.
- **A real desktop window.** It's separate from the game, so you can move it to another screen, resize it or double the size of everything. It remembers where you left it.
- **Potion storage is part of the bank.** It gets its own tab, and its value is counted from doses. You can switch between (1), (2), (3) and (4) dose bottles to see how many you have of each.
- **Take your bank with you.** The HTML export is a single file that opens in any browser and works like the window: tabs, search, prices and wiki links. The icons are included, so it also works offline.

## Everything it does

### Browse
- Tab values, and the value of the whole bank always in view
- Item prices or stack values under each item
- Details when you hover over an item: quantity, GE price, stack value, high alch and when it was last deposited
- Search, and sorting by stack value, item price, name or latest deposit
- Four themes: Old School, Dark, Black and Light
- A side panel for quick searches without opening the window

### Compare
- See what came in and what went out since your last visit, since you logged in, or since any snapshot
- Save snapshots, and browse or compare them later
- Follow the value of your bank over time

### Export
- HTML, PNG, TXT, CSV and JSON
- Choose the tabs, columns, order and filters, with a preview before you save
- The TXT export can use the same format as Bank Memory
- Optional automatic export when you close the bank

### Price chart (optional)
- An item's average price from the last 2 hours to 30 days, and what your stack was worth
- Off by default, because it uses an outside service. See [Your IP address](#your-ip-address).

Each account has its own bank, snapshots and history, picked automatically when you log in.

## Getting started

1. Log in and open your bank once.
2. Click the Bank Toolkit icon in the sidebar, then **Open window**.
3. Click an item to open its wiki page, or right-click it for more.

The plugin only reads your bank. It never clicks, moves items or sends anything to the game.

## Your data

Everything is saved on your own computer in `.runelite/plugin-data/bank-toolkit`, one file per account. Your bank is never sent anywhere. To delete everything saved for an account, open **Snapshots** in the window and choose **Delete all saved data**. Files you have exported are kept.

An exported file shows your bank to anyone you share it with.

## Your IP address

**What is it used for?** The plugin itself only needs a connection to load price charts. The prices come from the OSRS Wiki's service at `prices.runescape.wiki`. Like any website, it needs an address to send its reply to, so it sees your IP address and which item you looked up. It doesn't get your bank, your account or your character name.

**What does the plugin do with it?** Nothing. Bank Toolkit never reads, stores or shares your IP address.

**Can I say no?** Yes. The price chart is off until you turn it on in the plugin's settings, where RuneLite shows a warning about the third-party server. RuneLite shows the same warning when you turn it off. While the chart is off, the plugin makes no connections of its own, and you can still open an item's prices in your browser.

| Feature | Who sees the IP address | By default |
|---|---|---|
| Price chart in the plugin | prices.runescape.wiki | Off |
| Wiki and price pages | The website, through your browser | Only when you click |
| HTML export: load new prices when opened | prices.runescape.wiki sees whoever opens the file | Off |
| HTML export: Update button | prices.runescape.wiki sees whoever opens the file | Only when clicked |
| HTML export without included icons | static.runelite.net sees whoever opens the file | Icons are included |

## Good to know

- The bank is updated while you have it open in the game. Potions are read at the same time.
- Changing the dose size only changes how potions are shown. It doesn't affect the game or the value of your bank.
- Deposit times are tracked from the moment you install the plugin.
- Snapshots keep the prices from when they were saved.

## Running from source

1. Install a JDK, version 11 or newer.
2. Run `gradlew.bat run` on Windows, or `sh gradlew run` on Mac and Linux.
3. To log in with a Jagex account, see [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).

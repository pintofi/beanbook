# Balances

Balances shows every account as a tree, with what it holds. Parent accounts add up the accounts below them.

## Use it

1. Open **Balances** from the bottom bar.
2. Tap a group to open or close it. A line under each account shows its share of the account above it.
3. To narrow the list to some accounts, use **Filters**, then **Account**.
4. Use the **Units**, **At cost** and **Market value** switch to change how amounts are shown.

## Units, At cost and Market value

- **Units**: the exact amount of every commodity, nothing converted.
- **At cost**: what each holding was bought for, in the currency it was bought in.
- **Market value**: everything at the latest price, in your main (operating) currency. Needs `price` entries.

The same switch changes Home and the widgets, the way Fava's own switch does. Where there is no price, an amount is shown at cost; with no cost either, in its own units.

## Good to know

- Balances share the [filters](journal.md#filters) with Home and the Journal. With a period filter on, each balance is the amount held at the end of that period.
- Accounts are opened and closed from **More, Accounts**.

## If something goes wrong

- **A balance looks wrong.** Switch to **Units** to see the raw amounts, then open the account to read the entries behind it. Beancount's [tolerances and precision](https://beancount.github.io/docs/precision_tolerances/) explain small differences.

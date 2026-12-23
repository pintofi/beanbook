# Accounts

**More, Accounts** is where an account is opened or closed. Beancount needs an account to be open before an entry can use it.

## Open an account

1. Tap **Open an account**. The form stays folded once an account is open.
2. Enter a name such as `Expenses:Food`, the date it opens, and optionally the currencies it allows. Leave currencies empty to accept any; otherwise Beancount refuses others in this account.
3. Add a note if you want to keep something with the account, such as the bank or the last digits of its number.
4. Save. Beanbook offers **Undo**.

You can also open an account from the entry form, when an entry needs one that does not exist.

## Close an account

Open the account and choose a close date. Beancount refuses new entries to it from that date; its old entries stay. Closed accounts are listed under **Closed accounts**.

## Find an account

**Search accounts by name** narrows the list. Groups can be collapsed.

## Learn more

How accounts, currencies and booking work is Beancount's own subject: [language syntax](https://beancount.github.io/docs/beancount_language_syntax/#open) and [booking methods](https://beancount.github.io/docs/how_inventories_work/).

# Adding an entry from elsewhere

Beanbook opens a new entry form from outside the app, so a bank message or a receipt becomes an entry in a few taps. Nothing is written until you press **Save** in the form.

## Three ways in

- **The launcher shortcut.** Long-press the Beanbook icon and choose **Add a new entry**.
- **The Quick Settings tile.** Add **New entry** from the Quick Settings edit panel, then tap it from the notification shade. Android's own help: [edit Quick Settings](https://support.google.com/android/answer/9083864).
- **Sharing.** Choose Beanbook in another app's Share sheet.

With more than one ledger, each of these asks which ledger the entry goes into before the form opens. The open ledger is the first choice, and Cancel drops the share.

## Shared text

A bank message or a note becomes the description of the entry (one line, at most 300
characters). Beanbook also fills in the date if the text holds exactly one date with one meaning, such as `2026-12-10`
or `10 Dec 2026`, and the amount if it holds exactly one amount with a currency it can tell: a code such as `EUR` or
`INR`, or a symbol such as `€`, `£` or `₹`. A bare `$`, `¥`, `kr` or `Rs` is not read, because it could be several
currencies, and neither is a number such as `1,234` that could mean two things. Text that is empty, longer than
10,000 characters or holds control characters is refused with a sentence.

## Layouts for bank messages

A layout teaches Beanbook one kind of bank message: which part is the amount, which is the payee, which is the date,
and which parts change every time. Once a layout fits a message, the entry form opens already filled in.

### Make a layout

1. Share a bank message to Beanbook. If no layout fits it, the form shows **Make a layout**.
2. Press **Make a layout**. Step 1 is **Mark the message**.
3. Under **Pick a mark**, choose what you are marking: **Amount**, **Payee**, **Date**, **Changes each time** (a
   reference or a masked account number) or **Fixed words**. Then, in the message below, tap the pieces that mark
   covers. Beanbook guesses the amount and the date first, and moves on to the next mark by itself.
4. Check **What the layout reads** under the message. It shows how the amount and date are read, or what is wrong
   with a mark. If a date or amount could mean two things, such as `01/02/2027`, it asks which. Tap a marked piece
   again to turn it back into fixed words.
5. Press **Next**. Step 2 is **Name and account**: give the layout a name, the bank account the money moved through
   (a full account name such as `Assets:Bank`, or leave it empty), whether it is money out or in, and the currency.
6. Press **Save**. A layout is kept only if it reads the message you made it from; if not, the page says why.

Dates may name the month in English, German, French, Spanish, Italian, Portuguese or Dutch (`Jan 01, 2027`,
`1 März 27`), start with the year, or be all digits (`25/12/2026`). A date with no year, such as `12 Jan`, is taken as
the latest one up to the day after the message arrived. Amounts may use a point or a comma for decimals, with
thousands split by comma, point, space or apostrophe, including `1,23,456`. Mark only the number: the currency, a
minus, `Dr` and `Cr` stay fixed words. Amounts written with a word such as `lakh` are not read.

### Use it

Shared text that fits a layout arrives with the amount on the first posting, the opposite amount on the layout's bank
account when it has one, and the payee and date read from the message. You still press Save on the entry.

### Edit, switch off or delete

Layouts are kept per ledger and listed in More → Entry files. One switch turns them all off, each has its own, and the
menu beside it holds **Edit** and **Delete**. Edit opens the same two steps with the marks already in place; it changes
the marks, name, account, direction and currency, and leaves the number and date styles as they were.

### Good to know

- Words in a layout match whole words, so "on" does not match inside "AMAZON".
- Layouts are in a backup when you tick **Bank message layouts**.

### Texts from your bank (Expert edition)

1. Open **More → Entry files**. Under **Bank texts**, press **Add a sender**, type it and press **Save**. Each sender has a switch, and a
   menu to edit or delete it.
2. Turn on **Read bank texts**. Beanbook explains what it reads, then Android asks to allow texts.
3. If the switch stays off, the app says so and offers **App info**. A build installed from a file may need **Allow
   restricted settings** from that page's top menu first, then SMS under Permissions. The switch turns on by itself
   when you come back.

What to type as the sender:

- **It is the address the text arrives from, not a contact name.** Banks send from a name such as `HDFCBK`, or from a
  short number such as `1234`. A person sends from a phone number. Whatever name your Messages app shows for a saved
  contact is never what Beanbook sees, so type the number or name exactly as the message's details show it.
- **A bank name matches with its prefix.** `HDFCBK` matches `VM-HDFCBK` and `AD-HDFCBK-S`, but `HDFC` does not.
- **A number must match as it is written.** `1234` matches a sender of exactly `1234`; `+15551234567` does not
  match `5551234567`. Capital letters do not matter.

What happens to a text:

- It is read only when its sender is on the list and no code is in it (an OTP, verification code, password or PIN is
  never read).
- When one of your layouts fits it, the amount, payee and date wait under **Ready to add** on Home. One notice says
  so, without an amount or a name, and it shows nothing on the lock screen.
- **Add** opens the form in that entry's ledger, filled in from the layout; you still press Save.
- The text and its sender are never stored. What waits is kept for 7 days, at most 20 entries, and is not in a
  backup.

A text that no layout fits is ignored, so make a layout for each kind of message first. The Play edition does not
read texts.

### Notifications from your bank's app (Expert edition)

Some banks send a notification instead of a text.

1. Under **Bank app notifications**, in the same place, press **Choose apps**, tick the banking apps and press **Done**. Each row
   shows the app's icon, and chosen apps come first.
2. Turn on **Read app notifications**. Android sends you to its Notification access page.
3. Allow Beanbook there. Without that, nothing is read.
4. If Android calls the setting restricted, choose **Allow restricted settings** from the top menu of Beanbook's App
   info first. The app has buttons for both pages.

Then:

- Only notifications from the apps you ticked are opened; the rest are never looked at.
- They are read the same way as texts: one with a code in it is skipped, a layout must fit it, and the result waits
  under Ready to add.
- A bank that sends both a text and a notification for one payment is added once (same amount, currency, direction
  and date within 15 minutes).
- To stop, switch it off, or take Beanbook off the Notification access page.
- Switching it off also takes away Notification access, so switching it on again asks you to allow it again.

To make a layout from a notification, open **More → Entry files** and press **New layout**, then choose **From a
notification**. It lists what your chosen apps are showing now; a notification you have swiped away is not there. In
either edition, **New layout** also takes a message you paste, followed by **Next**.

The Play edition does not read notifications.

### What Beanbook reads, and what it keeps

Both features are off until you turn them on, and Beanbook explains what it does before Android asks. For bank texts,
Android passes every incoming text to Beanbook once it is allowed; Beanbook passes over any whose sender is not on
your list, and skips any that looks like it holds a one-time code, password or PIN. For bank app notifications, Beanbook
checks which app posted a notification before it opens it, and opens only those from apps you chose. When one of your
layouts fits, only the amount, payee and date, with the layout's name, currency and account, are kept: on this phone,
outside your ledgers and out of backups, for up to 7 days and 20 entries, until you add or dismiss them. The message,
its sender and the notification are never stored or logged, and Beanbook sends nothing from them anywhere. To stop,
turn the switch off in More → Entry files. You can also remove SMS under Permissions in App info, or turn Beanbook off
under Notification access.

## Rules for shared text

A rule is some words and an account: shared text that contains the words (any case) gets that
account on the first posting, and the form says which rule did it. Write rules in More → Entry files, or press Make a
rule in the form of a shared message. They are kept per ledger, can be switched off one by one or all at once, and an
account the ledger does not have is never filled in. A rule only fills a gap: you still see the entry and save it yourself.

## Shared photos and PDFs

A JPEG, PNG or PDF (up to ten at a time, each at most 25 MiB) opens the form with the
files attached as they are, the same as **Attach file** in the form. They are filed with the entry when you save.
A photo can be tidied with **Tidy as a scan** beside its name: it becomes a scanner page, cropped to the page found in it, with the style that suits it, and opens in the page editor to check. A PDF is never turned into a picture, because it would lose its text. Other file types are not
offered. A file share is refused while documents are being worked on and while the app is connected to a
server, because the server save carries no documents. Any share is refused while you have an entry open, so it
cannot replace what you are typing.

## If something goes wrong

- **"Finish or discard the entry you have open first."** Close the open form, then share again.
- **"Nothing in that share could be used."** The text was empty or the file type is not accepted. Photos and PDFs work; other files are not offered.

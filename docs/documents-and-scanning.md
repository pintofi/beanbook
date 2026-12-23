# Documents and the scanner

A document is a receipt, an invoice or a statement kept with your ledger and linked from a Beancount
`document` directive, so it travels with the ledger in backups and exports.

## Where to find it

**More, Documents** has two views:

- **Add** files a new document.
- **Organize** lists the documents in the ledger, lets you refile, unlink or delete one, and holds the
  Trash.

## Filing a document

Under **Add**:

1. **Scan pages** opens the scanner. **Attach a file**, in the menu beside it, takes a PDF or image you
   already have. To use photos from your gallery, tap the photos button inside the scanner.
2. Enter the account to file it under, for example `Expenses:Groceries`.
3. Give it a short name if you like (letters, numbers and dashes). It is added to the file name so you
   can tell documents apart.
4. Tap **Save as PDF and file** for scanned pages, or **File under this account** for an attached file.

A document that is in the ledger but not yet linked to an account appears under **Organize**. Its menu has
**File**.

The first time you file a document, Beanbook asks you to approve one line, `include
"files/documents.beancount"`, added to your main file. Documents are linked from that file. Nothing is
written until you approve it, and the save carries on once you do.

The file itself goes into `<documents folder>/<account path>/` inside the ledger, where the documents folder is the
first one your main file names with `option "documents"` (`documents` when it names none). A document attached to an
entry from the entry form goes to `<documents folder>/attached/` instead.

## The scanner

The scanner is the only part of Beanbook that uses the camera. Android asks for permission the first time
you photograph a page. If you refuse, attach files instead.

- **Shooting.** By default the scanner shoots a page as soon as it is in frame. You can switch automatic
  shooting off and tap the shutter yourself.
- **Toolbar.** One toolbar at the top holds the flash (off, on, automatic), the light, automatic shooting,
  cropping and the photo size.
- **Zoom.** A zoom control sits above the shutter.
- **Cropping.** The scanner finds the page and crops to it. Turn that off to keep the whole photo.
- **Style.** Automatic picks one for you. Document, Greyscale and Black and white are there to choose.
- **Review.** Tapping the tick opens the pages you took. Tap a page to rotate it, crop it or change how it
  is rendered, move it earlier or later, retake it, or add another page. **Page size** lays every page on A4
  or Letter paper instead of the shape it was photographed.

## Removing a document

Beanbook says which of two things you are doing:

**View** opens a document. The menu on its row has Share, Refile (File for one not yet linked) and these two:

- **Unlink** removes the `document` line, or the `document:` metadata on an entry, and keeps the file.
- **Delete file** moves the file to the Trash.

The Trash is under **Organize**. Tap a deleted document there to put it back where it was. Anything
in the Trash is deleted for good after 30 days.

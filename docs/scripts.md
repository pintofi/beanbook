# Scripts

**More, Scripts** runs a Python script once against the ledger you have open.

## Use it

1. Open **More, Scripts** and choose a script file.
2. Tap **Run**. Whatever the script prints appears below.
3. Tap **Cancel** to stop it. A script stuck inside one call finishes that call first.

The script is given the ledger's path in `ledger_path` and runs in the folder of your main file, so a relative path names a file beside your ledger. Beanbook keeps a copy of each script you run under **Your scripts**, so you do not have to find the file again. Removing it deletes that copy, not the file you picked.

## Safety

A script is not sandboxed. It runs with the app's permissions and can read and change your ledger and anything else the app can reach. Run only scripts you trust, and back up first.

## Learn more

Writing scripts against Beancount's own interfaces: [Beancount scripting and plugins](https://beancount.github.io/docs/beancount_scripting_plugins/#writing-scripts).

# Remote server

**More, Remote** points Beanbook at a Fava server you host yourself. It is a client, not a sync tool.

## Use it

1. Open **More, Remote** and enter the **Server address**.
2. Add a username and password if the server is behind a login. The password is stored in Android's keystore on this phone and is never included in a backup.
3. Tap **Connect**. Reports and the entry form now use the server.
4. Tap **Disconnect** to go back to the ledger on the phone.

## What it does and does not do

- You get Fava's reports and can add entries while the server is reachable.
- There is no copy on the phone, no editing of existing entries, and no two-way sync.
- An entry that may not have got through is kept on the phone. Retrying checks whether it arrived first, so it is not added twice.

## Security

- With `https://`, a certificate that cannot be verified stops the connection. There is no way past it.
- With `http://`, anyone on the network can read and change your ledger and entries, and your password is sent unencrypted. Use it only at home or over a VPN. Beanbook warns you before connecting, and never falls back to `http://` after `https://` fails.
- Fava has no login of its own. Put it behind one, such as a reverse proxy.

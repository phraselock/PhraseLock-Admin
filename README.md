# PhraseLock-Admin

Combined API + admin UI service (replaces plp-backend and plp-custom). One process, port 7070.
The service, the JAR and the files on the server are called `plp-admin`.

- `/api/mqtt/v1/validate/*` – device API (client certificates)
- `/admin/*` – admin UI (users, SmartCard, KeePass, FIDO, config)
- `/webauthn/*` – FIDO2 login with passkeys (public)

## Quick start

Debian or Raspberry Pi OS, as root or with sudo.

**Install** (on a PhraseLock-Bridge server this is done already, its installer includes plp-admin):

```bash
curl -sSL https://raw.githubusercontent.com/phraselock/PhraseLock-Admin/main/install.sh | bash
```

**Update:** run the same command again. Your settings are offered as defaults, the admin token and all data are kept.

**Uninstall:**

```bash
bash /opt/phraselock/uninstall-plp-admin.sh
```

It asks once, then removes the service, its nginx files and `/opt/phraselock/admin` with **all data**: users, passkeys, issued SmartCard
certificates, configuration. A database outside of this folder, the log `/var/log/plp-admin.log`, Java and the system user `phraselock` stay.
To remove a whole PhraseLock-Bridge server, see its [README](https://github.com/phraselock/PhraseLock-Bridge#quick-start).

If the file is not there (installed with 1.1.3 or earlier), download it first:

```bash
curl -fsSL https://raw.githubusercontent.com/phraselock/PhraseLock-Admin/main/uninstall.sh -o uninstall-plp-admin.sh
```

```bash
bash uninstall-plp-admin.sh
```

---

## Before you install: the questions and how to answer them

The installer (see [Quick start](#quick-start)) asks a handful of questions in a
text dialog. **Most of them you answer with Enter**: the default is right for a normal PhraseLock-Bridge server.
You can run the installer again at any time, your previous answers are offered as defaults and nothing is deleted.

**Have ready:**
- the MQTT user name and password of your broker (on a PhraseLock-Bridge server they are in
  `/opt/phraselock/credentials.txt`),
- the master password of your KeePass file, if you use one of your own.

| Question | What it is | Your answer |
|---|---|---|
| Stop and disable plp-custom / plp-backend? | Only if the old services are still running. They must not run together with plp-admin. | **Yes.** Nothing is deleted. |
| HTTP port | Where plp-admin listens, behind nginx. | **Enter** (7070). |
| Allowed IPs | Who may call the service directly. | **Enter** (127.0.0.1, because nginx runs on the same host). Add the proxy's IP only if nginx runs elsewhere. |
| Jetty max threads | Size of the thread pool. | **Enter** (10). |
| Enable KeePass integration? | Serves credentials from a KeePass file. | **Yes** if you use KeePass, otherwise No. |
| Enable the FIDO2 login? | Register and sign in with a passkey under `/webauthn/`. | **Yes** if you use it, otherwise No. |
| MQTT broker URL | Your mosquitto. | **Enter** (`ssl://localhost:8883`), or the address of your broker. |
| MQTT user name / password | Login at the broker. | **The values from your broker** (see "Have ready"). |
| mTLS client key / certificate | The service's own client certificate for the broker. | **Enter.** The defaults point to the PhraseLock-Bridge PKI. |
| Path to the .kdbx file | Your KeePass database. | **Enter** for the demo database that the installer downloads, or the path of your own file. |
| KeePass master password | Opens that file. | The password of your file. For the demo database a hint with the demo password appears: **change it** afterwards (KeePassXC → Change Master Password, then `keepass.properties`). |
| Service UUID | Identifies your server in the QR codes of the mobile app. | **Enter** (a random one is suggested, keep it). |

**At the end** the installer shows the **admin token** once. Write it down; it is also in
`/opt/phraselock/admin/admin-setup.txt` (root and the service only). You need it for the admin UI.

**Then continue in the browser:** `https://<your domain>/admin/setup` shows what is still to be done, offers the client certificate
(`.p12`) for download, restarts plp-admin and shows `admin-setup.txt` (without the token).

**Then request the licence token** (free of charge); without it no device gets a certificate:

1. Open the page **Licence** (`https://<your domain>/admin/licence`), enter organisation, email and the domain of the server, **Request token**.
2. Copy the three lines shown (`pl.core.jwt`, `pl.core.jwt.ec.pub.x` and `.y`) and put them in place of the lines with the same names under
   **Configuration → Application**.
3. Page **Setup** → **Restart plp-admin**.

For a domain that is registered already the organisation can stay empty. The overview warns 60 days before the token ends; request a new one in the same way.

PhraseLock checks that the domain belongs to your server and calls `https://<your domain>/api/mqtt/v1/validate/domain`. The web server must forward
this address to plp-admin **without asking for a client certificate**. PhraseLock-Bridge up to v0.4.0 answers with 403: run its installer again, or copy
the `location` from its [phraselock.conf](https://github.com/phraselock/PhraseLock-Bridge/blob/main/PLPServer/etc/nginx/sites-available/phraselock.conf).

---

## Installation (Debian / Raspberry Pi OS)

The commands are under [Quick start](#quick-start). The installer downloads the JAR of the latest GitHub release, asks for the settings with
`whiptail` (port, allowed IPs, KeePass, FIDO2 login, MQTT) and installs a systemd service.
Run it again to update: existing settings are offered as defaults, the admin token and the ECC key pair are kept.

| What | Where |
|---|---|
| JAR, config, databases, certs | `/opt/phraselock/admin` (owner `phraselock`; the service writes the SQLite database and the CRL there) |
| Service | `plp-admin` (user `phraselock`), log `/var/log/plp-admin.log` (root and group `adm` only) |
| nginx | `/etc/nginx/phraselock.d/plp-admin.conf` (`/admin/` to the plp-admin port; the check of the client certificate is in it, commented out, see [Login](#login-to-the-admin-ui); requests with `?token=` are not logged) |
| Uninstaller | `/opt/phraselock/uninstall-plp-admin.sh`, see [Quick start](#quick-start) |
| Demo KeePass file | `/opt/phraselock/admin/keepass-phraselock.kdbx` (service only). plp-admin keeps the permissions of a KeePass file that belongs to the service; those of your own file you set yourself. |
| nginx, FIDO2 login | `/etc/nginx/phraselock.d/plp-webauthn.conf` (`/webauthn/`, public) |
| MQTT CA for issuing client certificates, certificate of the API CA | symlinks in `certs/CA/service` to `/opt/phraselock/pki-scripts` (PhraseLock-Bridge) |
| Restart of Mosquitto from the page **Devices** | plp-admin creates `/opt/phraselock/admin/restart-mosquitto.request` (`mosquitto.restart.file` in `mqtt.properties`), `plp-mosquitto-restart.path` sees it and runs `/opt/phraselock/restart-mosquitto.sh` as root. Only if Mosquitto runs on the same server. |
| Client certificate (`.p12`) for the API | `/opt/phraselock/pki-scripts/clients-api/<domain>/<domain>.p12` (PhraseLock-Bridge), named by `api.p12.file` in `application.properties`; plp-admin may read it (group `phraselock`) and offers it for download on the pages **Setup** and **Client Certificates** |
| Restart of plp-admin from the page **Setup** | plp-admin ends with an error code, systemd starts it again (`Restart=on-failure`). Only with `Environment=PLP_ADMIN_RESTART=true` in `plp-admin.service`, otherwise the page shows the command. |
| Summary of the installation | `/opt/phraselock/admin/admin-setup.txt` (root and the service), also on the page **Setup** |
| Public keys of the phones (KeePass sync) | the database; listed and deleted under `/admin/keepass-device` |

All certificates of an installation, who signs and checks them and how long they are valid:
[docs/certificates.md](docs/certificates.md). The page **Certificate Authorities**
(`/admin/authority`) shows the CAs, the certificate of plp-admin for the broker, and whether the private keys are available; a key that is not on the server can be entered there.
The page **Devices** (`/admin/device`) shows the phones and PCs with their certificates, each can get a name and can be blocked. The page **Client Certificates**
(`/admin/certificate`) creates new client certificates (`.p12`) for PC, Mac and browser.

**Blocking a device:** it gets no new certificate at once. For Mosquitto to refuse its existing ones too, a revocation list is needed
(`mqtt.crl.file` in `mqtt.properties`, `crlfile` in Mosquitto). The installer of PhraseLock-Bridge sets it up, the steps by hand are in
[docs/certificates.md](docs/certificates.md#blocking-a-device). Restart Mosquitto after each change, with the button on the page or by hand (`systemctl restart mosquitto`).

**Same certificate again:** a device that sends its public key gets its existing certificate at each request, as long as that is valid for at least one more
year. **Issue new certificate** on the page **Devices** has the next request answered with a new one.

- **Replaces plp-backend and plp-custom.** They must not run at the same time (plp-custom uses the same port). If the
  installer finds them running or enabled it offers to stop and disable them (`systemctl stop` / `disable`).
  Nothing is deleted. An old nginx include `plp-backend.conf` becomes `plp-admin.conf`: the old file is
  renamed to `plp-backend.orig_con_f` (kept, not included by nginx) and the installer writes the new one.
- **Licence token (plp-core JWT)**: the installer does not ask for it and keeps an existing one. Without one the certificate API refuses requests until
  it is requested on the page **Licence** and set in `application.properties` (restart the service afterwards).
- **Ownership:** files you copy into `/opt/phraselock/admin` as root must be given to the service user again
  (`chown phraselock:phraselock`), otherwise the service stops with an `AccessDeniedException`.
- The SmartCard CA (`certs/CA/smartcard`) is not set up by the installer.
- **Called by PhraseLock-Bridge:** the PLPServer installer runs this installer (from the latest release tag) and
  pre-fills the MQTT URL, user and password through the environment variables `PLP_ADMIN_MQTT_URL`,
  `PLP_ADMIN_MQTT_USER` and `PLP_ADMIN_MQTT_PASS`. The dialogs still appear with these values filled in; an
  existing configuration always wins.

---

### Switching to another JAR by hand

The service always starts `plp-admin.jar`, a symlink to the versioned JAR. After copying a new
`plp-admin-<version>.jar` into `/opt/phraselock/admin`, point the link to the highest version and
restart the service with:

```bash
sudo scripts/link-latest-jar.sh                         # /opt/phraselock/admin, plp-admin
```

To go back, delete or rename the newer JAR and run it again, or set the link yourself
(`ln -sfn plp-admin-<version>.jar plp-admin.jar`).

A new JAR changes neither the settings nor the service. What the installer sets up is missing until it runs again: the download of the
`.p12` (`api.p12.file`), the button **Restart plp-admin** (`PLP_ADMIN_RESTART`) and the button **Restart Mosquitto** (`mosquitto.restart.file`),
see the table under [Installation](#installation-debian--raspberry-pi-os).

## Database

All data is in one SQLite database, `phraselock.db` next to the JAR: users, SmartCards with certificates and private
keys, the devices with their certificates (without keys), KeePass users, public keys of the phones, FIDO keys and the sessions of the admin UI. **It contains private keys**, only the service
user may read it (the file is created with mode 600). They can be encrypted, see [Key encryption](#key-encryption).

- `db.file` in `application.properties` is the absolute path of the database; the installer enters it. Empty means
  `phraselock.db` next to the JAR. The directory must exist and be
  writable for the service user. To move the database, stop the service, move the file and change the path.
- If the file cannot be used, the service does not start and writes the reason to the log. It never starts with
  another, empty database instead.
- **Update from 1.0.5 or earlier:** this version does not take over the separate databases of those versions (`users.db`,
  `smartcard-users.db`, `keepass-users.db`, `peer-config.db`). Install 1.0.6 first and start it once.
- References are protected by the database itself (foreign keys): a user with entries and a SmartCard with
  certificates cannot be deleted.
- **The page Database** (`/admin/database`) shows all tables with their purpose, structure, references and rows, exactly as they are
  stored and with nothing left out. It only reads. What must not be seen there must not be in the database in the clear either:
  private keys can be [encrypted](#key-encryption) and of the session ids of the admin UI only the SHA-256 hash is stored.
  The codes in the SmartCard QR codes and the sessions of `/webauthn/login.html` are only in the memory: after a restart of
  plp-admin an open QR code has to be created again and the users sign in there again. These sessions end after 30 days.
  So a copy of the database does not open a session. The exception are FIDO registration codes that have not been used yet: they are
  stored as they are, because the page **FIDO Keys** shows them.
- **Update from version 4 of the database or earlier:** everybody has to sign in once more.

### Key encryption

The page **SmartCard Key Encryption** (`/admin/smartcard-user/encryption`, opened from the page **SmartCards**, which also shows the state)
sets a password for the private keys of the SmartCards (`smartcard_certs.key_pem`).
It protects copies, backups and snapshots of the database. It does not protect against someone who is root on the running server.

- **Until a password is set nothing changes**, the keys are stored as they are. **Encrypt keys** encrypts all of them in one transaction
  and removes the previous content from the database file.
- **After each start of plp-admin** the password has to be entered once (**Unlock**). Until then no SmartCard can be issued or
  delivered (QR code, P12). Revoking, sign-in, KeePass, FIDO and the certificates of phones and PCs work without it.
- **Forget password** locks the keys again without a restart, for example after a card has been delivered. They stay encrypted in the
  database, **Unlock** makes them usable again.
- **Change password** asks for the current one. It also creates a new AES key and encrypts all private keys again.
- **Lost password:** the private keys are lost, nobody can recover them. **Delete private keys** removes them and the password.
  SmartCards that are on a phone keep working, another phone needs a new certificate.
- **Older copies are not changed.** Delete backups of the database, or keep them as safe as
  the keys. After a change of the password a backup still opens with the password that was valid at that time.
- The keys of the CAs and the key for the MQTT broker are files and are not covered, see [docs/certificates.md](docs/certificates.md).

How it works: a random AES-256 key encrypts each private key (AES-GCM, bound to the serial number of its certificate). The table
`key_encryption` holds this AES key, encrypted with a key that Argon2id derives from the password. In the clear it exists only in the
memory of plp-admin. The code is in `plp.lib.KeyProtection` and `plp.crypto.KeyCipher`; the exact format, with a
program that reads the keys without plp-admin, is in [docs/certificates.md](docs/certificates.md#reading-encrypted-smartcard-keys).

### Structure, versions and other databases

| File | Purpose |
|---|---|
| `plp/lib/DB.java` | Interface with every access to the database, without SQL |
| `plp/lib/DBSqlite.java` | Implementation for SQLite: all SQL, version number, migration steps |
| `resources/db/phraselock.sql` | The tables of a new SQLite database |
| `plp/lib/DBFactory.java` | Selects the implementation (`db.type`) |

`UserStore`, `SmartCardUserStore`, `SmartCardCertStore`, `DeviceStore`, `DeviceCertStore`,
`KeePassUserStore`, `PeerConfigStore`, `PendingUserDao`, `CredentialDao`, `DatabaseStore` and `AdminSessionDao` only pass the calls on to `DB`.

- **Change the tables:** edit `phraselock.sql`, raise `CURRENT_DB_VERSION` in `DBSqlite` and add the step from the
  previous version to `migrate()`. A new table also gets an entry in `DatabaseTable` with its purpose for the page **Database**. At the start all missing steps run in one transaction. A database with a newer version
  than the program is refused.
- **Connect another database** (PostgreSQL, SQL Server, …): write a class that implements `DB`, for example
  `DBPostgres`, add its JDBC driver to `build.gradle`, its name to the enum `DbType` and the class to `DBFactory`, and
  select it with `db.type`.

## Texts and languages

The texts of the admin UI and of the public FIDO pages are in one file per language in `src/main/resources/text`: `text_en.properties` and
`text_de.properties`. `ui.language` in `application.properties` selects the language, `en` is the default.

```properties
USER_ARCHIVE=Archive user
USER_DELETE_QUESTION=Delete {0}?
```

- The names are those in `plp/ui/Text.java`, `{0}` is replaced by the program and must stay in the text. The files are UTF-8.
- **Another language:** copy one of the files, for example to `text_fr.properties`, and translate it.
- A file can also be next to the JAR, then no new build is necessary. It has priority, line by line: to change single texts of `en` or `de`,
  these lines are enough.
- A new text needs its name in `Text.java` and a line in each file in `src/main/resources/text`, a test checks this.
- A text that is missing in another language is shown in English. Lines that cannot be used are in the log at the start.
- In the public pages in `src/main/resources/public/webauthn` `{{NAME}}` stands for a text. The scripts of the admin UI get their texts from
  `data-…` attributes of the page.
- Always English: the log, the installer, names of settings and tables, and the technical answers of the API.

## FIDO2 login (passkeys)

The FIDO2 server is part of plp-admin.

| What | Where |
|---|---|
| Registration codes and keys | `/admin/fido`, also at the user on the page **Users** |
| Pages for the users | `/webauthn/register.html`, `/webauthn/login.html`, `/webauthn/dashboard.html` |
| Endpoints | `POST /webauthn/register/start`, `/register/finish`, `/login/options`, `/login/verify`, `/logout`, `GET /webauthn/session`, `/webauthn/domain` |

- **Register a key:** create the user with an email, **New code**, give the code to the user. It registers exactly one
  key on `register.html`. **Delete code** withdraws an unused code. A user can have any number of keys.
- Your own pages can use the same endpoints; `register.html` and `login.html` in
  `src/main/resources/public/webauthn` show how.
- A key belongs to one domain; `register.html` shows which. Normally it is the domain of that page. `webauthn.rpid` sets
  a domain above it for registration and login, for example `company.com`: a key registered on `admin.company.com` then
  also works on `login.company.com`. Set it before the first key is registered: keys of another domain no longer work.
  Do not use a domain that you share with others.
- **nginx** (without the installer): `/webauthn/` is public, but must point to `/webauthn/` of plp-admin and never to
  `/`, otherwise `/admin/` would be reachable below it, past the settings for `/admin/`.

```nginx
location /webauthn/ {
    proxy_pass          http://localhost:7070/webauthn/;
    proxy_set_header    Host              $host;
    proxy_set_header    X-Real-IP         $remote_addr;
    proxy_set_header    X-Forwarded-For   $proxy_add_x_forwarded_for;
    proxy_set_header    X-Forwarded-Proto $scheme;
}
```

- `webauthn.enabled=false` switches the endpoints and pages off, `webauthn.signcount.check` controls the check of the
  sign counter.

## Login to the admin UI

`/admin/login` accepts the FIDO key of an administrator or the admin token (`admin.token`). A session lasts 8 hours,
**Sign out** ends it earlier. The login page can be reached from the internet: after the setup, use FIDO keys and switch the token off.

**Client certificate as an additional condition:** both ways are off after a new installation, so that the setup works in every browser.
Import the `.p12` certificate first, browsers without it then get only an error.

- **nginx (recommended):** in `/etc/nginx/phraselock.d/plp-admin.conf` remove the `#` before `if ($ssl_client_verify != SUCCESS) { return 403; }`, then
  `nginx -t && systemctl reload nginx`. Browsers without the certificate do not reach plp-admin at all. The installer keeps the line as it is, active or not.
- **plp-admin:** `admin.client.certificate=true` in `application.properties`, then restart. This works without the console, but plp-admin itself refuses.

For the setting in plp-admin: the page **Application** refuses to save `true` in a browser without a certificate. nginx checks the certificate and passes the result on in
`X-Client-Verify`; a web server of your own must always set this header and `X-Forwarded-For` itself. Without a web server in between
(`localhost`, SSH tunnel) no certificate is asked for. Way back without one: set `false` on the server and restart.

**Set up the login with a FIDO key:**

1. Sign in with the token.
2. **Users**: create or select the person, **New code**, and register a key with it on the page linked there.
   The page must have the same domain as the admin UI, unless `webauthn.rpid` covers both. With an IP
   address in the browser only the token works.
3. **Users → Administrator → Make administrator.** All keys of this person can sign in now, also those registered later.
   A key alone is not enough: other users with a key cannot sign in here.
4. Optional: `admin.login.token=false` switches the token off. It takes effect after a restart and only if there is an
   administrator with a key. If all keys are lost, set it to `true` on the server and restart.

- The navigation shows who is signed in.
- The device always asks for a fingerprint, face or PIN.
- Archiving a person or removing the administrator ends their sessions of the admin UI at once.
- `/admin/config?token=…` (or another page, or `/admin/login?token=…`) signs in and opens the page without the token in the address, only with `admin.login.token=true`. This one call is
  still in the history of the browser and in the log of nginx; the login page avoids that.
- With an empty `admin.token` and without an administrator's key the admin UI is open without a login, but only on the server itself
  (`localhost`) and for browsers with a client certificate.

## Users

Four pages, each with its own list:

| Page | Table | What it is for |
|---|---|---|
| **Users** (`/admin/user`) | `users` | The persons (name, email) and what is assigned to them |
| **SmartCards** (`/admin/smartcard-user`) | `smartcard_users` | Windows account, certificates, QR code, P12 |
| **KeePass Users** (`/admin/keepass-user`) | `keepass_users` | Label, filter tags, QR code |
| **FIDO Keys** (`/admin/fido`) | `users`, `credentials` | Registration codes, registered keys |

- The lists show the first 100 entries (`Found.LIST_LIMIT`), the search runs on the server and finds all of them. With
  more than 20 free entries the selection for **Assign** gets a search field of its own (`Found.SELECT_LIMIT`).
- **Archive user** hides a user and everything assigned. Nothing is deleted except an open registration code and the
  sessions of the user. FIDO keys can no longer register or sign in. **SmartCard certificates stay valid until they are
  revoked, and phones already set up for KeePass keep syncing.** **Show archived** lists archived users, **Restore**
  brings them back. Their email stays reserved.
- **Delete user** works only if nothing is assigned.
- **Delete SmartCard** works only if there are no certificates for it: revoke and delete them first. A deleted
  certificate also leaves the CRL and is accepted again until it expires, so archiving the user is usually better.
- SmartCards and KeePass users work with or without an assigned person. The assignment (column `user_id`) is for the
  overview only; certificates, tags and phones are not affected by it.
- Assign on the page **Users**: select the person, choose an entry, **Assign**. The selection offers the entries that
  belong to nobody. **Open** leads to the entry on its own page. A person can have several entries of each kind.
- **Create user** (at an entry that belongs to nobody) creates the person with name and email of the entry and assigns
  the entry. If there is already a user with this email, nothing is created; assign the entry on the page **Users**.
- **Unassign** keeps the SmartCard or KeePass entry, it only belongs to nobody afterwards.
- SmartCards and KeePass users of an archived user are hidden on their pages. Open them from the archived user
  (**Show archived**, select the user, **Open**), for example to revoke a certificate.
- The username of a SmartCard is fixed while there are certificates for it.

## SmartCard certificates

plp-admin issues the certificates for the virtual smartcard on the phone: one per user, with its own card GUID,
delivered to the phone through a QR code and revocable through a CRL. How a domain controller (Samba lab DC)
uses CA, certificates and CRL is described in [docs/smartcard-lab-samba.md](docs/smartcard-lab-samba.md).

### Issuing and revoking cards (admin UI)

`/admin/smartcard-user`, select a SmartCard, section Certificates:

1. **Issue new certificate…** (confirmation popup) creates key + certificate and stores both in
   the database. Nothing else happens.
2. **QR code** (per certificate row, QR valid for N minutes) creates an enrollment token for exactly that
   certificate and shows a popup with the JSON `{"smartcard":{"token":"…","upn":"…","guid":"…"}}` (the guid is created when the certificate is issued and stored with it) plus the QR code. Only one token
   per user exists: a new one replaces the older. By default a token is not consumed and only expires;
   with `card.token.singleuse=true` it works for exactly one successful delivery.
3. The phone calls `POST /api/mqtt/v1/validate/smartcard` with `devId`, `qrc` (pairing check against plp-core)
   and `token`. The answer carries `crt` (hex PKCS#12), `pwd` (fresh random password), `upn`, `valid`, `ccrt`.
   The PKCS#12 is built per request and not stored. Revoked certificates are refused. With
   `card.key.delete.after.enrollment=true` the private key is deleted from the database right after this
   delivery; the certificate stays (list, CRL), QR code and P12 are then no longer available for it.
4. **P12** (per certificate row) downloads the PKCS#12 with a password you type in; nothing is stored.
5. **Revoke / Reinstate** changes the status and rewrites the CRL files (`card.crl.file`, DER, and
   `card.crl.file`.pem). plp-admin does not copy them anywhere: whoever validates the cards has to get the
   file (see [docs/smartcard-lab-samba.md](docs/smartcard-lab-samba.md) for the Samba lab DC).
6. **Delete** (only on revoked rows, after a confirmation) removes the certificate with its key from the database. Its entry
   also leaves the CRL, so the KDC accepts that certificate again if it has not expired. Delete only what you no longer
   need to keep revoked.

Buttons QR code / P12 are shown only for active certificates that have a stored key. Certificates issued
before the key was stored show "–". Revoked is revoked: no QR code, no P12, and the API refuses them.

### Configuration in plp-admin

`smartcard.properties` (defaults in `src/main/resources/`, overridden by the file next to the JAR / working directory).
The installer does not create it: the page **Configuration → SmartCard** shows the defaults and creates the file with **Save**.
Settings:

- `ca.cert`, `ca.key` – certificate and key of the CA that signs the cards, both named explicitly (PKCS#8 or
  traditional PEM key). Single CA: `root-ca.crt` / `root-ca.key`; two-tier PKI: `intermediate-ca.crt` /
  `intermediate-ca.key` (made by `scripts/smartcard/ca-create-intermediate.sh`)
- `ca.chain` – optional, PEM with the certificates above `ca.cert` (`ca-chain.pem`: intermediate + root). They are
  added to the PKCS#12. Leave blank without an intermediate. Certificates issued by plp-admin now always carry
  Subject/Authority Key Identifier
- `card.domain` – default UPN domain
- `card.cert.type`, `card.cert.bits` – rsa / ecc and key size
- `card.crl.file` – where the CRL is written (DER; a PEM copy gets the extra suffix `.pem`)
- `card.crl.url` – optional CRL distribution point written into new card certificates. The Samba KDC does not
  use it (it reads the local file), and Windows only checks the KDC certificate here, so it can stay empty in
  the lab. Set it (e.g. `http://dc.ad.example.test/intermediate-ca.crl`) when cards are also validated by
  something else, e.g. a real Windows DC. Certificates issued before it was set do not have it.
- `card.token.ttl.minutes` – default validity of a QR token (can be overridden per QR code in the UI)
- `card.token.singleuse` – `true`: a QR token works for exactly one delivery; `false` (default): reusable until it expires
- `card.key.delete.after.enrollment` – `true`: delete the card's private key from the database after delivery to the
  phone, so it exists only in the phone's keystore (a new phone then needs a new certificate); `false` (default): keep it

The private key of each card is stored in the database, unless `card.key.delete.after.enrollment=true` removes it after
delivery. Without a password for the [key encryption](#key-encryption) it is not encrypted, so protect that file
(the server generates the key because the phone side is endpoint-agnostic and iOS cannot create RSA CSRs).

---

## Development and release

The admin UI follows the style of the Phrase-Lock apps: `src/main/resources/public/css/plp-admin.css` holds all
colors and sizes, `src/main/resources/icons/` the symbols (Phosphor Light, MIT license), `plp.ui.Page` the page
frame and shared building blocks.

The JavaScript is in `src/main/resources/public/js`: `plp-admin.js` for all pages, the other files for one page each.
The header `Content-Security-Policy` allows only these files; a script or an `onclick` written into a page does not run.
Pages pass values to the scripts in `data-…` attributes, for example `data-confirm` for a question before a form is sent.

```sh
./gradlew shadowJar          # build/libs/plp-admin-<version>.jar (version in build.gradle)
java -jar build/libs/plp-admin-<version>.jar
```

Run it from the project folder: `application.properties`, `mqtt.properties`, `keepass.properties` and
`smartcard.properties` next to the JAR or in the working directory override the defaults bundled in the JAR
(these files, the databases and `certs/CA/` are in `.gitignore`).

### Tests

```sh
./gradlew test                                  # all, a little more than a minute
./gradlew test --tests plp.ui.ListTest          # one class
```

The tests (`src/test/java`, JUnit) start plp-admin in a process of its own and use it like a browser; the FIDO key is
one in software (`plp.support.FidoKey`), plp-core a stand-in (`plp.support.PlpCore`). Port, configuration, CA and database are in a temporary directory that is
deleted afterwards, the files in the project folder are not touched. The report is
`build/reports/tests/test/index.html`. Not covered: MQTT, KeePass sync, the JavaScript of the pages, real phones
and real FIDO keys.

With a new database version: put the previous `phraselock.sql` into `src/test/resources/db` and extend `StartTest`, which
compares a migrated database with a new one.

### Release

Run the tests, raise `version` and `archiveVersion` in `build.gradle`, commit and push, build the JAR and publish it
(`gh release create vX.Y.Z build/libs/plp-admin-X.Y.Z.jar`). Both installers use the latest release: `install.sh`
takes the JAR from it, and the PhraseLock-Bridge installer (PLPServer) fetches `install.sh` from the release tag, so
a change to the installer only reaches those installations with a new release.

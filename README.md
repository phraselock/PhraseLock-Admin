# PhraseLock-Admin

The service of a PhraseLock server: it gives phones and computers their certificates and has the admin UI for users, SmartCards, KeePass, passkeys and settings. On the server the service, the JAR and the files are called `plp-admin`.

**You want to set up a PhraseLock server?** Start with [PhraseLock-Bridge](https://github.com/phraselock/PhraseLock-Bridge#quick-start), its installer includes plp-admin.

All documentation, with search: [docs.phraselock.com](https://docs.phraselock.com)

## Quick start

Debian 13 or the current Raspberry Pi OS (64-bit), as root or with sudo.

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
To remove a whole PhraseLock-Bridge server, see its [README](https://github.com/phraselock/PhraseLock-Bridge#uninstall).

If the file is not there (installed with 1.1.3 or earlier), download it first:

```bash
curl -fsSL https://raw.githubusercontent.com/phraselock/PhraseLock-Admin/main/uninstall.sh -o uninstall-plp-admin.sh
```

```bash
bash uninstall-plp-admin.sh
```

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

The token is free of charge. In addition, using your own server requires a Personal or Business licence for PhraseLockPort, see the [FAQ](https://phraselock.com/faq).

PhraseLock checks that the domain belongs to your server and calls `https://<your domain>/api/mqtt/v1/validate/domain`. The web server must forward
this address to plp-admin **without asking for a client certificate**. PhraseLock-Bridge up to v0.4.0 answers with 403: run its installer again, or copy
the `location` from its [phraselock.conf](https://github.com/phraselock/PhraseLock-Bridge/blob/main/PLPServer/etc/nginx/sites-available/phraselock.conf).

## The admin UI

| Page | What it is for |
|---|---|
| **Setup** | What is still to be done, download of the `.p12`, restart of plp-admin |
| **Licence** | Licence token of this server |
| **Users** | The persons, and which SmartCard, KeePass entry and FIDO keys belong to them |
| **SmartCards** | Issue, deliver and revoke card certificates |
| **KeePass Users** | Label, tags and QR code for the phone |
| **FIDO Keys** | Registration codes and registered keys |
| **Devices** | Names and certificates of the phones and PCs, blocking a device |
| **KeePass Devices** | Stored keys of the synchronized phones |
| **Certificate Authorities** | Who signs, until when, and the private keys for it |
| **Client Certificates** | New `.p12` for PC, Mac and browser |
| **Database** | All tables, read only |
| **Configuration** | Settings: Application, MQTT, SmartCard, KeePass |

**KeePass:** each KeePass user gets the entries of the KeePass database that carry one of the tags. The QR code sets up the phone.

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

## Where things are

One process, port 7070:

- `/api/mqtt/v1/validate/*` – device API (client certificates)
- `/admin/*` – admin UI (users, SmartCard, KeePass, FIDO, config)
- `/webauthn/*` – FIDO2 login with passkeys (public)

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

- **Licence token (plp-core JWT)**: the installer does not ask for it and keeps an existing one. Without one the certificate API refuses requests until
  it is requested on the page **Licence** and set in `application.properties` (restart the service afterwards).
- **Ownership:** files you copy into `/opt/phraselock/admin` as root must be given to the service user again
  (`chown phraselock:phraselock`), otherwise the service stops with an `AccessDeniedException`.
- The SmartCard CA (`certs/CA/smartcard`) is not set up by the installer.
- **Called by PhraseLock-Bridge:** the PLPServer installer runs this installer (from the latest release tag) and
  pre-fills the MQTT URL, user and password through the environment variables `PLP_ADMIN_MQTT_URL`,
  `PLP_ADMIN_MQTT_USER` and `PLP_ADMIN_MQTT_PASS`. The dialogs still appear with these values filled in; an
  existing configuration always wins.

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
see the table under [Where things are](#where-things-are).

## Backup

Everything that cannot be created again is in `/opt/phraselock`, except the passwords of the broker. As root:

```bash
systemctl stop plp-admin
```

```bash
(umask 077; tar czf /root/phraselock-backup.tar.gz /opt/phraselock /etc/mosquitto/.passwd_8883)
```

```bash
systemctl start plp-admin
```

- The file contains **private keys and passwords**. Keep it as safe as the server itself, and not only on the server.
- A KeePass file or a database (`db.file`) outside of `/opt/phraselock` is not included.
- The root keys are not included if you have moved them away, as recommended.

## If something does not work

The page **Setup** shows open steps and whether the broker is connected. The log is `/var/log/plp-admin.log`, that of the broker `/var/log/mosquitto/mosquitto_8883.log`.

| What you see | Reason and remedy |
|---|---|
| 502 in the browser | plp-admin is starting, wait some seconds. If it stays: the reason is in the log. |
| 403 on `/admin/` | The check of the client certificate is active and this browser has none, see [Login](#login-to-the-admin-ui). |
| Licence: PhraseLock could not confirm the domain | Port 443 must be reachable from the internet, and `/api/mqtt/v1/validate/domain` without a client certificate. |
| No device gets a certificate | The licence token is missing or has ended: page **Licence**. |
| Only a PC or Mac gets no certificate | The `.p12` is missing or in the wrong place: Windows **Local Machine**, Mac keychain **login**. |
| KeePass sync does nothing on one phone, for example after installing the app again | Delete its entry on the page **KeePass Devices**. |
| `AccessDeniedException` in the log | A file in `/opt/phraselock/admin` belongs to root: `chown phraselock:phraselock <file>`. |
| A blocked device is still connected | Restart Mosquitto, page **Devices**. |

## Upgrading from plp-backend or plp-custom

- **Replaces plp-backend and plp-custom.** They must not run at the same time (plp-custom uses the same port). If the
  installer finds them running or enabled it offers to stop and disable them (`systemctl stop` / `disable`).
  Nothing is deleted. An old nginx include `plp-backend.conf` becomes `plp-admin.conf`: the old file is
  renamed to `plp-backend.orig_con_f` (kept, not included by nginx) and the installer writes the new one.

## Documentation

- [Users and SmartCards](docs/users-and-smartcards.md)
- [FIDO2 login (passkeys)](docs/fido2.md)
- [Certificates](docs/certificates.md)
- [Database and key encryption](docs/database.md)
- [Languages, development and release](docs/development.md)

## License

MIT, see [LICENSE](LICENSE).

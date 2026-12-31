# Database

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

## Key encryption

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
- The keys of the CAs and the key for the MQTT broker are files and are not covered, see [certificates.md](certificates.md).

How it works: a random AES-256 key encrypts each private key (AES-GCM, bound to the serial number of its certificate). The table
`key_encryption` holds this AES key, encrypted with a key that Argon2id derives from the password. In the clear it exists only in the
memory of plp-admin. The code is in `plp.lib.KeyProtection` and `plp.crypto.KeyCipher`; the exact format, with a
program that reads the keys without plp-admin, is in [certificates.md](certificates.md#reading-encrypted-smartcard-keys).

## Structure, versions and other databases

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

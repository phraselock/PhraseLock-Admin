# Users and SmartCards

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
uses CA, certificates and CRL is described in [smartcard-lab-samba.md](smartcard-lab-samba.md).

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
   file (see [smartcard-lab-samba.md](smartcard-lab-samba.md) for the Samba lab DC).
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
delivery. Without a password for the [key encryption](database.md#key-encryption) it is not encrypted, so protect that file
(the server generates the key because the phone side is endpoint-agnostic and iOS cannot create RSA CSRs).

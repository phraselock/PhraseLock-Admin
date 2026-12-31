# Certificates: who signs what, who checks it, where it lives

One page for all certificates of a PhraseLock installation: the server (PLPServer from PhraseLock-Bridge with
plp-admin), the optional proxy and the optional SmartCard logon. It describes the current state.
Whoever wants to run it on another system or without plp-admin: see [Replacing plp-admin](#replacing-plp-admin).

`<domain>` is the public name of the server, `<proxy>` that of the proxy.

## Overview

There are five separate areas. A certificate of one area is worth nothing in another.

| # | Area | Proves | Signed by | Checked by | Structure |
|---|---|---|---|---|---|
| 1 | Server | the server to phones and PCs | Let's Encrypt | phones, PCs | public CA |
| 2 | API | a PC or browser to the server | API CA | nginx, port 443 | root + intermediate |
| 3 | MQTT | a phone, a PC or plp-admin to the broker | MQTT CA | Mosquitto, port 8883 | root + intermediate |
| 4 | Proxy tunnel | proxy and server to each other | proxy CA | frps and frpc | one CA, no intermediate |
| 5 | SmartCard | a user to the Windows domain | SmartCard CA | domain controller, Windows | root + intermediate |

Every area has a root of its own. With a common root, Mosquitto would also accept the certificates of the API.
Area 1 uses a public CA because clients (notably iOS 26 and later) reject self-signed server certificates.

**Servers installed with PhraseLock-Bridge v0.3.0 or earlier** have a single CA without an intermediate in the areas 2 and 3. They
keep it, also when the installer runs again; what is said about root and `make_intermediate.sh` does not apply to them.
To change that, see [Adding an intermediate to an existing server](#adding-an-intermediate-to-an-existing-server).

```mermaid
flowchart LR
  LE["Let's Encrypt"] --> SRV["server certificate<br/>nginx, Mosquitto"]
  APIR["API root"] --> API["API intermediate"]
  API --> P12["client certificate .p12<br/>PC, Mac, browser"]
  MQR["MQTT root"] --> MQ["MQTT intermediate"]
  MQ --> DEV["device certificates<br/>phones, PCs"]
  MQ --> ADM["client certificate<br/>of plp-admin"]
  PX["proxy CA"] --> FRPS["frps certificate"]
  PX --> FRPC["frpc certificate"]
  ROOT["SmartCard root"] --> INT["SmartCard intermediate"]
  INT --> CARD["card certificates"]
  INT --> KDC["KDC certificate<br/>lab only"]
```

## Who creates it, and for how long

| Area | Certificate | Created by | When | Valid |
|---|---|---|---|---|
| 1 | server certificate | certbot | installation, then automatically (`certbot-renew.timer`) | 90 days |
| 2 | API CA: root, intermediate | `clients-api/make_ca.sh` | installation, once | 20 years, 10 years |
| 2 | client certificate `.p12` | `clients-api/make_client.sh`; further ones also plp-admin, page **Client Certificates** | installation; later as needed | 10 years |
| 3 | MQTT CA: root, intermediate | `clients-mqtt/make_ca.sh 8883` | installation, once | 20 years, 10 years |
| 3 | client certificate of plp-admin | `clients-mqtt/make_client.sh 8883` | installation of plp-admin, once | 10 years |
| 3 | device certificate, device sends its public key (Windows, Linux, Android; iOS and Mac if the app does so) | plp-admin, `ClientCert.issueFromPublicKey` | on request of the device | 10 years |
| 3 | device certificate as PKCS#12 (iOS and Mac without a public key) | plp-admin, `ClientCert.issuePkcs12`, `issuePkcs12WithEku` | on request of the device | 20 years |
| 4 | proxy CA | `server/make_ca.sh` | installation of the proxy, once | 10 years |
| 4 | frps certificate | `server/make_server.sh` | every run of the proxy installer | 10 years |
| 4 | frpc certificate | `server/make_client_frp.sh` | installation of the proxy | 10 years |
| 5 | SmartCard root | `scripts/smartcard/ca-create.sh` | by hand, once | 10 years |
| 5 | SmartCard intermediate | `scripts/smartcard/ca-create-intermediate.sh` | by hand, once | 5 years |
| 5 | card certificate | plp-admin, `SmartCardCert.issue` | **Issue new certificate…** in the admin UI | 2 years |
| 5 | KDC certificate | `scripts/smartcard/ca-issue-kdc.sh` | by hand, lab only | 10 years, 5 years below an intermediate |

A certificate is accepted only as long as the CAs above it are valid too. A device certificate for 20 years therefore
ends with the MQTT intermediate after at most 10 years, or later if that is renewed (see [Renewing](#renewing)).

The scripts of the areas 2 to 4 belong to [PhraseLock-Bridge](https://github.com/phraselock/PhraseLock-Bridge)
(`PLPServer/pki-scripts`, `PLPProxyServer/pki-scripts`), those of area 5 to this repository.

## Where the files are

`/opt/phraselock/pki-scripts` is `PKI`, `/opt/phraselock/admin` is `ADMIN`. The private keys are the files to protect.

| Area | File | Path | Read by |
|---|---|---|---|
| 1 | certificate and key | `/etc/letsencrypt/live/<domain>/` | nginx through links in `/etc/nginx/certs`, Mosquitto through a copy in `/etc/mosquitto/certs` |
| 2 | intermediate and root in one file | `PKI/clients-api/CA/ca.intermediate.<domain>.pem` | nginx, link `/etc/nginx/certs/ca.client.pem`; plp-admin, only to show it |
| 2 | **intermediate key** | `PKI/clients-api/CA/ca.intermediate.<domain>.key` | `make_client.sh` |
| 2, 3 | **root keys**, password-protected | `PKI/*/CA/root.*.key` after the installation; copy them away, then delete them | `make_intermediate.sh` |
| 2, 3 | root certificates | `PKI/*/CA/root.*.pem` | `make_intermediate.sh` |
| 2 | `.p12` for PC, Mac, browser | `PKI/clients-api/<domain>/<domain>.p12` | plp-admin (`api.p12.file`) for the download on the pages **Setup** and **Client Certificates** |
| 3 | intermediate and root in one file | `PKI/clients-mqtt/CA/ca.intermediate.mqtt_8883.pem` | Mosquitto, link in `/etc/mosquitto/client-ca.8883.d`; plp-admin |
| 3 | **intermediate key** | `PKI/clients-mqtt/CA/ca.intermediate.mqtt_8883.key` | plp-admin, link in `ADMIN/certs/CA/service` (`ca.directory`) |
| 3 | certificate and key of plp-admin | `PKI/clients-mqtt/mqtt_8883/` | plp-admin, links in `ADMIN/certs` (`tls.client.cert`, `tls.client.key`) |
| 3 | keys of the devices | on the device only | the device |
| 4 | CA, frps and frpc certificates | proxy: `/opt/phraselock/pki-scripts-proxy/server/` | frps, links in `/etc/frp/certs` |
| 4 | frpc certificate and key | server: `/etc/frp/certs/` | frpc, copied by hand from the proxy |
| 5 | **root key** | not on the server, keep it offline | `ca-create-intermediate.sh` |
| 5 | intermediate certificate and **key** | `ADMIN/certs/CA/smartcard/` (`ca.cert`, `ca.key`, `ca.chain`) | plp-admin |
| 5 | card certificates and **their keys** | `phraselock.db`, table `smartcard_certs`, encrypted if a password is set on the page **SmartCard Key Encryption** | plp-admin |
| 3 | revocation list | `mqtt.crl.file` | Mosquitto (`crlfile`) |
| 5 | revocation list | `card.crl.file` and the same name with `.pem` | domain controller, Windows |

The CA folder of area 4, and those of the areas 2 and 3 on servers installed with v0.3.0 or earlier, also hold the CA key a second
time as `ca.*.pkcs8.key`. Nothing reads this copy. `mqtt_8883.pkcs8.key` is something else: the key plp-admin uses for the broker.

## How a device gets its certificate

1. A PC or Mac calls `/api/mqtt/v1/validate/clientcert` and shows its client certificate from area 2. nginx refuses the call without it.
   Phones call `clientcertios` or `clientcertand`, for them nginx asks for no client certificate.
2. plp-admin asks plp-core whether the pairing data of the device is valid (`pl.core.jwt`). If not, there is no certificate.
3. plp-admin signs with the MQTT intermediate. Windows, Linux and Android send a public key and get the certificate, their private key never leaves the
   device. iOS and Mac can do the same; without a public key plp-admin creates the key pair and sends it as PKCS#12 with a random password; it does not keep a copy.
4. plp-admin writes device ID, system and, for PC, Mac and Linux, the licence number from plp-core (table `devices`) and the certificate with serial number and end date (table `device_certs`) to its database,
   without any key. A device that registers again keeps its entry.
   **With the same public key it gets the same certificate again**, as long as it is valid for at least one more year and the CA still has the same key. Otherwise, and
   always with PKCS#12, it gets one more certificate. **Issue new certificate** on the page **Devices** has the next request answered with a new one.
5. The device uses the certificate for Mosquitto. The broker also asks for user name and password.
   plp-admin itself does not check the certificate of the broker (`ACCEPT_ALL_CERTS` in `MqttService`).

A SmartCard is fetched with `/api/mqtt/v1/validate/smartcard` and the token from the QR code, see
[SmartCard certificates](users-and-smartcards.md#smartcard-certificates). Phones have no client certificate of area 2, so nginx has a
`location` of its own for this path, like the one for `clientcertios`; pairing check and token protect it. Without that
`location` (servers installed with PhraseLock-Bridge up to v0.3.0) the phone gets 403.

## Private keys of the CAs

| Key | Needed for | On the server? |
|---|---|---|
| root keys (areas 2, 3) | renewing the intermediate | no: copy them away after the installation, then delete them |
| API CA (area 2) | a new `.p12` | not necessary, nginx only needs the certificate |
| MQTT CA (area 3) | new phones and PCs; those with a certificate work without it | as you like, see below |
| SmartCard CA (area 5) | issuing, revoking and reinstating cards | as you like, see below |

Either the key file stays on the server: plp-admin reads it whenever it signs. Or it is kept elsewhere and entered when it is needed.
The page **Certificate Authorities** (`/admin/authority`) shows for each CA which of the two applies:

| Shown | Meaning |
|---|---|
| Read from file | the file is there and belongs to the CA |
| Entered, in memory only | the key was entered on this page |
| Missing | there is no file, plp-admin has no right to read it, it has a password, or it belongs to another CA |

If it is missing, the page has a field for it: drop the `.key` file there, choose it or paste its text, and enter its password if it
has one. plp-admin takes the key only if it belongs to the certificate of the CA. It is only kept in the memory of plp-admin, until
**Forget key** or a restart, and is not written to a file, the database or the log. During this time every administrator who is signed
in can use it.

- **MQTT:** without the key new phones and PCs cannot be registered. Enter it, register them, press **Forget key**.
- **API:** the installer of plp-admin gives the file to root only, plp-admin cannot read it then. A new `.p12` is created on the page
  **Client Certificates** with a name and a password. It is downloaded; plp-admin keeps no copy and no list of them.
- **SmartCard:** revoking works without the key, but the revocation list is only written when the key is entered. Until then Windows
  accepts the card. The page says so.

For the root keys and the API CA the page also shows the command that deletes the file. The root of area 5 is not checked, plp-admin
does not know where it is.

## Renewing

| Area | What | How |
|---|---|---|
| 1 | server certificate | automatically |
| 2 | intermediate | `cd PKI/clients-api && ./make_intermediate.sh <root key file>`, then `systemctl reload nginx` |
| 3 | intermediate | `cd PKI/clients-mqtt && ./make_intermediate.sh 8883 <root key file>`, then `systemctl restart plp-admin`, then `systemctl restart mosquitto` |
| 3 | client certificate of plp-admin | `cd PKI/clients-mqtt && ./make_client.sh 8883`, then `systemctl restart plp-admin` |
| 4 | frps certificate | run the PLPProxyServer installer again; it keeps the CA |
| 4 | frpc certificate | on the proxy `cd /opt/phraselock/pki-scripts-proxy/server && ./make_client_frp.sh <a-new-name>`, then copy the files and run the PLPProxyClient installer again, see its `README.txt` |
| 4 | proxy CA | only with a new CA, then both certificates are new too |
| 5 | intermediate | by hand with the root key, see [scripts/smartcard](../scripts/smartcard/README.md) |
| 5 | card certificate | **Issue new certificate…** on the page **SmartCards** |

Run the commands as root on the server. `<root key file>` is the copy of `root.*.key`, for example on a USB stick; the script asks
for its password. Name and key of the intermediate stay the same, only the end date changes: **no device needs a new certificate.**
The previous file is kept next to it with the date in its name. The page **Certificate Authorities** shows the commands of the areas 2 and 3.

The certificates below the intermediate have an end date of their own. Those of the devices are replaced when the device sends a
request in the last year before the end.

If the key of an intermediate has fallen into the wrong hands, move `ca.intermediate.*.key` and `.pem` of the area away and run the same
command. It then creates a new key, and all certificates signed with the old one are refused. After that: a new `.p12` in area 2
(`make_client.sh <password>` or the page **Client Certificates**); `make_client.sh 8883`, the plp-admin installer (it sets the file permissions) and new
certificates for all devices in area 3.

## Revoking

| Area | How |
|---|---|
| 1 | certbot (`certbot revoke`) |
| 2 | not possible for a single certificate, only with a new intermediate key |
| 4 | not possible for a single certificate, only with a new CA |
| 3 | **Block** on the page **Devices**, see [below](#blocking-a-device) |
| 5 | **Revoke** in the admin UI, plp-admin writes the revocation list |

With a new intermediate key all devices of the area need new certificates, see [Renewing](#renewing). When moving to a new CA for another reason, Mosquitto
can trust the old and the new one at the same time (one link per CA in `client-ca.8883.d`), so the devices can move one after the
other.

### Blocking a device

**Block** on the page **Devices** has two effects:

1. At once: plp-admin gives the device no new certificate, not even a SmartCard. The device is recognized by its ID.
2. After a restart of Mosquitto: the broker refuses all certificates of the device. plp-admin writes their serial numbers to the revocation
   list, signed by the MQTT intermediate. **Unblock** takes them out again.

Mosquitto reads the list only when it starts, and a device that is connected stays connected until then. Therefore after each change press **Restart Mosquitto** on the page **Devices**, or:

```sh
sudo systemctl restart mosquitto
```

PhraseLock-Bridge sets up the list during the installation. By hand it is done once, in this order:

1. The certificate of plp-admin itself has to be signed by the intermediate. On servers where the intermediate was added later, it is still
   signed by the root, and **Mosquitto refuses every certificate that the root has signed directly** as soon as it uses the list. The page
   **Certificate Authorities** shows the issuer. New certificate: `cd PKI/clients-mqtt && ./make_client.sh 8883`, then
   `chgrp phraselock mqtt_8883/mqtt_8883.pkcs8.key && chmod 640 mqtt_8883/mqtt_8883.pkcs8.key` (plp-admin must be able to read it) and restart plp-admin. A phone or PC
   whose certificate is still from the root has to be registered again.
2. `ADMIN/mqtt.properties`: `mqtt.crl.file=/opt/phraselock/admin/certs/mqtt.crl.pem`, then restart plp-admin. It creates the list, at
   first an empty one.
3. Mosquitto, in the file with `listener 8883`: `crlfile /opt/phraselock/admin/certs/mqtt.crl.pem`, then restart Mosquitto. It does not
   start if the file is missing.

plp-admin needs the private key of the MQTT intermediate to write the list. If it is not on the server and not entered, the device gets no
new certificate, but the list stays as it was until the key is entered. The list is valid as long as the intermediate: Mosquitto refuses
**all** devices with an expired one. plp-admin writes it again at every start, so restart both after renewing the intermediate.

## The pages in plp-admin

**Certificate Authorities** (`/admin/authority`):

- the CAs of the areas 2 and 3 (`ca.*.pem` in `ca.directory`) and 5 (`ca.cert`, `ca.chain`), with their issuer and end date,
- their private keys, see [above](#private-keys-of-the-cas),
- the certificate plp-admin uses for the broker, at the CA that issued it.

**Client Certificates** (`/admin/certificate`): a form for a new `.p12`, and the download of the one created during the installation. The
page **Setup** (`/admin/setup`) offers the same download.

**Devices** (`/admin/device`):

- the phones and PCs, with a search for name, device ID, licence number (only PC, Mac and Linux) and serial number. Each device can get a name and can be blocked, see
  [Revoking](#revoking).
- the certificates issued to a device, and which one it gets at its next request: the existing one or a new one. **Issue new certificate** changes that; the
  previous certificates stay valid. The key of the device stays the same, so if it may have been stolen, block the device. Certificates issued by plp-admin 1.0.6 and earlier are not in the list. The end date is the one of
  the CA if the CA ends first.
- **Delete** removes a single certificate that is not used any more from the list. This does not revoke it: the broker still accepts it until it expires.
  A device that still uses it keeps working and gets another certificate with its next request. The newest certificate of a device cannot be deleted,
  it is probably the one in use, and none of a blocked device: they have to stay in the revocation list.

The last 90 days before the end are marked, the commands that renew the intermediates of the areas 2 and 3 and the certificate of plp-admin are always shown.
Not shown: the server certificate (area 1) and the proxy (area 4).

## Checking it yourself

All commands only read. Run them as root on the server.

```sh
# all own CA certificates of the installation: name, issuer, end date
for f in /opt/phraselock/pki-scripts/*/CA/*.pem /opt/phraselock/admin/certs/CA/smartcard/*.crt; do echo "$f"; openssl x509 -in "$f" -noout -subject -issuer -enddate; done

# end date of the server certificate
openssl x509 -in /etc/nginx/certs/server.crt -noout -enddate

# which CAs does Mosquitto trust?
ls -l /etc/mosquitto/client-ca.8883.d

# was a certificate signed by this CA?
openssl verify -CAfile /opt/phraselock/pki-scripts/clients-mqtt/CA/ca.intermediate.mqtt_8883.pem /opt/phraselock/admin/certs/mqtt_8883.crt
```

Subject and issuer are the same: a CA without anything above it. They differ: signed by the CA named as issuer.

## Replacing plp-admin

Everything can be moved to another system, and plp-admin can be replaced by a program of its own. CAs, server and client certificates
come from scripts that only need `openssl`, nginx and Mosquitto are configured with ordinary files. This section describes what
plp-admin itself does with certificates and keys. The examples do the same with `openssl` 3 or later.

Not described here: the KeePass sync over MQTT (`plp.processor`) and the FIDO2 login (see [FIDO2 login](fido2.md)).
A replacement needs them only if they are used.

### What has to be moved

The page **Database** shows all tables and how they belong together.

| What | From | Needed for |
|---|---|---|
| MQTT root and intermediate, with the key of the intermediate | `PKI/clients-mqtt/CA` | phones and PCs keep their certificates |
| API root and intermediate, with the key of the intermediate | `PKI/clients-api/CA` | PCs keep their `.p12` |
| SmartCard CA with its key, `ca-chain.pem` | `ADMIN/certs/CA/smartcard` | cards stay valid |
| root keys | wherever they were put | renewing the intermediates |
| scripts and `pki.conf.txt` | `PKI`, `scripts/smartcard` | new certificates |
| broker configuration and passwords | `/etc/mosquitto` | the broker |
| `pl.core.jwt`, `pl.core.url` and the public key next to them | `ADMIN/application.properties` | checking the pairing |
| tables `smartcard_users`, `smartcard_certs` | `phraselock.db` | the revocation list; delivering a card to another phone |
| tables `devices`, `device_certs` | `phraselock.db` | the list of the devices, which of them are blocked, and the issued certificates |

If the name of the server or the port changes, the phones and PCs have to be set up again.

### Requests of the phones and PCs

The devices send `POST /api/mqtt/v1/validate/<type>` with JSON. All values are texts. A refused request also has
status 200, `valid` tells the difference.

| `<type>` | From | nginx asks for a client certificate |
|---|---|---|
| `clientcert` | Windows, Linux, Mac | yes |
| `clientcertios`, also `clientcertmd` | iOS | no, except for `clientcertmd` |
| `clientcertand` | Android | no |
| `smartcard` | iOS, Android | no |

`GET /api/mqtt/v1/validate/domain` is not for devices: plp-core calls it, without a client certificate, while plp-admin requests its licence
token (page **Licence**). It returns the challenge of this request and otherwise 404. Like `clientcertios` it needs a `location` of its own in nginx.

| Field | Content |
|---|---|
| `devId`, `qrc` | pairing data, always required |
| `os` | `win`, `linux` (`win` up to version 1.1.6 of the Linux client), `apple` (Mac), `ios` or `android`; required, except for `smartcard` |
| `port` | port of the broker, selects the CA (`mqtt_<port>`); required, except for `smartcard` |
| `tls` | name of the broker; must not be empty except for `smartcard`, plp-admin does not use it |
| `defaultMode` | `0` or something else, selects the OID in the certificate, see below |
| `oidExt` | only iOS: end of the OID, `0` if it is missing |
| `pubpemb64` | public key as PEM, in Base64; required for Windows, Linux and Android. iOS and Mac without it get a PKCS#12 |
| `token` | only `smartcard`: from the QR code |
| `asXML` | `1`: the answer is `<root><valid>1</valid>…</root>` instead of JSON |

**First the pairing is checked:** `POST <pl.core.url>/api/plp/v1/validate/licverify/` with `{"devId":"…","qrc":"…"}` and the header
`Authorization: Bearer <pl.core.jwt>`. Only the answer `"valid":"1"` counts; `orf` in it is the licence number, it may be missing. Never leave this out: it is what protects the requests that
come without a client certificate.

| Answer to | Fields |
|---|---|
| Windows, Linux, Android; iOS and Mac with `pubpemb64` | `valid` = `1`, `certb64` (certificate as PEM, in Base64), `serialnr` (hex), `ccrt` = `0` |
| iOS, Mac without `pubpemb64` | `valid` = `1`, `crt` (PKCS#12 in hex), `pwd` (its password, new for each request), `ccrt` = `0` |
| `smartcard` | the same as for iOS, and `upn` |
| refused | `valid` = `0` |

The QR code of a SmartCard contains `{"smartcard":{"token":"…","upn":"…","guid":"…"}}`. The token is a random text that plp-admin keeps
in its memory for one certificate, with an end time.

### Certificates for phones and PCs

| | With `pubpemb64` | Mac, iOS without `pubpemb64` |
|---|---|---|
| Key | from the device, P-256 | created by plp-admin, P-256; not kept |
| Subject | `CN=com.phraselock.clientcert` | see the example, `CN` ends with `.c` or `.d` |
| Valid | 10 years | 20 years |

Both: serial number random, signed with ECDSA and SHA-256, `CA:FALSE`, `digitalSignature`, and two purposes: `clientAuth` and an
OID of PhraseLock. **The devices find their certificate by this OID**, a wrong one means no connection:

| `defaultMode` | OID | `CN` for Mac, iOS |
|---|---|---|
| `0` | `1.3.6.1.4.1.59269.100.12` | `com.phraselock.cc.c` |
| anything else | `1.3.6.1.4.1.59269.100.13` | `com.phraselock.cc.d` |
| anything else, request `clientcertios` | `1.3.6.1.4.1.59269.100.1.<oidExt>` | `com.phraselock.cc.d` |

The broker does not look at subject and OID, only at the CA. plp-admin takes the company (`O`) for Mac and iOS from the CA.

```bash
# Windows, Linux, Android: device.pub is the public key from pubpemb64
CA=ca.intermediate.mqtt_8883
OID=1.3.6.1.4.1.59269.100.12

cat > device.cnf <<EOF
basicConstraints = CA:FALSE
keyUsage = digitalSignature
extendedKeyUsage = clientAuth,$OID
EOF
openssl x509 -new -force_pubkey device.pub -subj "/CN=com.phraselock.clientcert" -set_serial "0x$(openssl rand -hex 32)" \
  -days 3650 -sha256 -CA $CA.pem -CAkey $CA.key -extfile device.cnf -out device.pem
```

```bash
# Mac, iOS: with a key of its own and as PKCS#12. device.cnf as above
CA=ca.intermediate.mqtt_8883
CN=com.phraselock.cc.c
PASSWORD=$(openssl rand -hex 16)

openssl ecparam -name prime256v1 -genkey -noout -out phone.key
openssl pkey -in phone.key -pubout -out phone.pub
openssl x509 -new -force_pubkey phone.pub -set_serial "0x$(openssl rand -hex 32)" \
  -subj "/O=Example Ltd/CN=$CN" \
  -days 7300 -sha256 -CA $CA.pem -CAkey $CA.key -extfile device.cnf -out phone.pem
openssl x509 -in $CA.pem -out ca-only.pem   # only the first certificate of the file, without the root
openssl pkcs12 -export -legacy -inkey phone.key -in phone.pem -certfile ca-only.pem -name client -passout "pass:$PASSWORD" -out phone.p12
```

`-legacy` selects the same old encryption that plp-admin uses for the PKCS#12 (3DES, RC2, SHA-1). Whether all devices also read the newer
one has not been tested.

### Certificates of the SmartCards

RSA with 2048 bits or as set in `card.cert.type` and `card.cert.bits`, valid for 2 years. Windows needs the user name (UPN) and the purpose
`msSmartcardLogin` in it.

```bash
CA=intermediate-ca
CN="Anna Example"
UPN=anna@example.com

cat > card.cnf <<EOF
basicConstraints = CA:FALSE
subjectKeyIdentifier = hash
authorityKeyIdentifier = keyid,issuer:always
keyUsage = critical,digitalSignature,keyEncipherment
extendedKeyUsage = clientAuth,msSmartcardLogin
subjectAltName = otherName:msUPN;UTF8:$UPN
# only if card.crl.url is set:
# crlDistributionPoints = URI:http://crl.example.com/intermediate-ca.crl
EOF
openssl genrsa -out card.key 2048
openssl pkey -in card.key -pubout -out card.pub
openssl x509 -new -force_pubkey card.pub -subj "/CN=$CN" -set_serial "0x$(openssl rand -hex 16)" \
  -days 730 -sha256 -CA $CA.crt -CAkey $CA.key -extfile card.cnf -out card.pem
```

For ECC the key usage is `critical,digitalSignature,keyAgreement`. The phone gets a PKCS#12 as above, with the name of the user as `-name`,
followed by the CA and the certificates above it (`ca-chain.pem`).

**Revocation list:** signed by the SmartCard CA, one entry with serial number, time (`revoked_at`) and the reason `privilegeWithdrawn` for each
row of `smartcard_certs` with `status = 'revoked'`. plp-admin writes a new one after each change, valid for 10 years, as DER (`card.crl.file`)
and as PEM.

### Reading encrypted SmartCard keys

`smartcard_certs.key_pem` is a private key as PEM (PKCS#8). If there is a row in the table `key_encryption`, it is encrypted:

| Value | Format |
|---|---|
| `key_encryption.salt` | Base64, 16 bytes |
| `memory_kb`, `iterations`, `parallelism` | parameters of Argon2id, version 1.3 |
| `key_encryption.wrapped_key` | Base64: nonce (12 bytes), encrypted AES key (32 bytes), tag (16 bytes) |
| `smartcard_certs.key_pem` | `enc1:` and Base64: nonce (12 bytes), encrypted PEM, tag (16 bytes) |

1. The password (Unicode form NFC, UTF-8) and the salt give a key of 32 bytes with Argon2id.
2. With it AES-256-GCM decrypts `wrapped_key`; additional data: the text `key_encryption`. The result is the AES key.
3. With this one AES-256-GCM decrypts each `key_pem`; additional data: the `serial_hex` of the row.

This program prints all keys. It needs `openssl` 3.2 or later and the Python package `cryptography`. The password is visible in the process list
while `openssl` runs, so do it on a computer that nobody else uses.

```python
import base64, getpass, sqlite3, subprocess, sys, unicodedata
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

def decrypt(key, data, name):
    return AESGCM(key).decrypt(data[:12], data[12:], name.encode())

db = sqlite3.connect(sys.argv[1])
salt, memory, iterations, lanes, wrapped = db.execute(
    "SELECT salt, memory_kb, iterations, parallelism, wrapped_key FROM key_encryption").fetchone()
password = unicodedata.normalize("NFC", getpass.getpass()).encode()

options = [f"hexpass:{password.hex()}", f"hexsalt:{base64.b64decode(salt).hex()}", f"memcost:{memory}", f"iter:{iterations}", f"lanes:{lanes}"]
lock = subprocess.run(["openssl", "kdf", "-keylen", "32", "-binary"] + [x for o in options for x in ("-kdfopt", o)] + ["ARGON2ID"],
                      capture_output=True, check=True).stdout
key = decrypt(lock, base64.b64decode(wrapped), "key_encryption")

for serial, stored in db.execute("SELECT serial_hex, key_pem FROM smartcard_certs WHERE key_pem IS NOT NULL"):
    print(serial)
    print(decrypt(key, base64.b64decode(stored.removeprefix("enc1:")), serial).decode())
```

## Adding an intermediate to an existing server

Servers installed with PhraseLock-Bridge up to v0.3.0 have a single CA in the areas 2 and 3, the page **Certificate Authorities** shows
"No intermediate" and their files are named `ca.<name>.pem` and `.key`. The script `ca_to_root.sh` makes this CA the root and creates an
intermediate below it. **Nothing has to be set up again:** the CA keeps its name and its key, so all certificates of phones, PCs, browsers and plp-admin stay valid. Only the certificate
of the CA itself is signed again, because the old one does not allow another CA below it.

Run everything as root on the server.

**1. Scripts.** Copy `PLPServer/pki-scripts` of PhraseLock-Bridge to the server, here to `/root/pki-new`, without its `pki.conf.txt`
files: the ones on the server stay and get one more line. Copy `PLPServer/ca_to_root.sh` to `/root`.

```sh
cd /opt/phraselock/pki-scripts
cp -a . ../pki-scripts.backup
cp -R /root/pki-new/. .
sed -i '/^duration /i duration_root = 7300' clients-api/pki.conf.txt clients-mqtt/pki.conf.txt
```

**2. Area 3, phones and PCs.** The script asks for a new password for the root key. Mosquitto finds a CA by its name, so it needs a link
for the root and one for the intermediate.

```sh
/root/ca_to_root.sh /opt/phraselock/pki-scripts/clients-mqtt 8883
cd /etc/mosquitto/client-ca.8883.d
./add-client-ca.sh /opt/phraselock/pki-scripts/clients-mqtt/CA/root.mqtt_8883.pem
./add-client-ca.sh /opt/phraselock/pki-scripts/clients-mqtt/CA/ca.intermediate.mqtt_8883.pem
systemctl restart mosquitto
```

**3. Area 2, PC, Mac and browser.**

```sh
/root/ca_to_root.sh /opt/phraselock/pki-scripts/clients-api
ln -sf /opt/phraselock/pki-scripts/clients-api/CA/ca.intermediate.*.pem /etc/nginx/certs/ca.client.pem
nginx -t && systemctl reload nginx
```

**4. Links of plp-admin.** The intermediates are named `ca.intermediate.*`, the single CAs were `ca.*`. This needs a plp-admin that knows
the new names (newer than 1.0.6).

```sh
cd /opt/phraselock/admin/certs/CA/service
rm -f ca.*
ln -s /opt/phraselock/pki-scripts/clients-*/CA/ca.intermediate.*.pem /opt/phraselock/pki-scripts/clients-*/CA/ca.intermediate.*.key .
```

**5. Keys.** Copy `root.*.key` of both areas to a safe place and delete them on the server, see
[Private keys of the CAs](#private-keys-of-the-cas). The previous `ca.*.key` is now the root key, but without a password: also delete
its other copies, for example in `pki-scripts.backup`. `ca_to_root.sh` and `pki-new` are not needed any more.

Certificates issued before were signed by the root. A new intermediate key, see [Renewing](#renewing), does not make them invalid; for
that the area needs a new CA (`make_ca.sh`).

## Terms

| Term | Meaning |
|---|---|
| CA | signs certificates. Its certificate is public, its key is the secret. |
| Root | CA at the top, signed by itself. Whoever checks certificates trusts it. |
| Intermediate | CA signed by a root. It signs the daily certificates, so the root key can stay offline. |
| Client certificate, mTLS | not only the server shows a certificate, the device does too. |
| PKCS#12, `.p12` | one file with certificate and private key, protected by a password. |
| CRL | list of the revoked certificates, signed by the CA. |

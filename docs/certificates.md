# Certificates: who signs what, who checks it, where it lives

One page for all certificates of a PhraseLock installation: the server (PLPServer from PhraseLock-Bridge with
plp-admin), the optional proxy and the optional SmartCard logon. It describes the current state.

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

**Servers installed with PhraseLock-Bridge v0.3.0 or earlier** have a single CA without an intermediate in the areas 2 and 3. They
keep it, also when the installer runs again; what is said about root and `make_intermediate.sh` does not apply to them.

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
| 2 | client certificate `.p12` | `clients-api/make_client.sh`; further ones also plp-admin, page **Certificates** | installation; later as needed | 10 years |
| 3 | MQTT CA: root, intermediate | `clients-mqtt/make_ca.sh 8883` | installation, once | 20 years, 10 years |
| 3 | client certificate of plp-admin | `clients-mqtt/make_client.sh 8883` | installation of plp-admin, once | 10 years |
| 3 | device certificate, device sends its public key (Windows, Android) | plp-admin, `ClientCert.issueFromPublicKey` | on request of the device | 10 years |
| 3 | device certificate as PKCS#12 (iOS, Mac) | plp-admin, `ClientCert.issuePkcs12`, `issuePkcs12WithEku` | on request of the device | 20 years |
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
| 2 | `.p12` for PC, Mac, browser | `PKI/clients-api/<domain>/<domain>.p12` | copied by hand to the PC |
| 3 | intermediate and root in one file | `PKI/clients-mqtt/CA/ca.intermediate.mqtt_8883.pem` | Mosquitto, link in `/etc/mosquitto/client-ca.8883.d`; plp-admin |
| 3 | **intermediate key** | `PKI/clients-mqtt/CA/ca.intermediate.mqtt_8883.key` | plp-admin, link in `ADMIN/certs/CA/service` (`ca.directory`) |
| 3 | certificate and key of plp-admin | `PKI/clients-mqtt/mqtt_8883/` | plp-admin, links in `ADMIN/certs` (`tls.client.cert`, `tls.client.key`) |
| 3 | keys of the devices | on the device only | the device |
| 4 | CA, frps and frpc certificates | proxy: `/opt/phraselock/pki-scripts-proxy/server/` | frps, links in `/etc/frp/certs` |
| 4 | frpc certificate and key | server: `/etc/frp/certs/` | frpc, copied by hand from the proxy |
| 5 | **root key** | not on the server, keep it offline | `ca-create-intermediate.sh` |
| 5 | intermediate certificate and **key** | `ADMIN/certs/CA/smartcard/` (`ca.cert`, `ca.key`, `ca.chain`) | plp-admin |
| 5 | card certificates and **their keys** | `phraselock.db`, table `smartcard_certs` | plp-admin |
| 5 | revocation list | `card.crl.file` and the same name with `.pem` | domain controller, Windows |

The CA folder of area 4, and those of the areas 2 and 3 on servers installed with v0.3.0 or earlier, also hold the CA key a second
time as `ca.*.pkcs8.key`. Nothing reads this copy. `mqtt_8883.pkcs8.key` is something else: the key plp-admin uses for the broker.

## How a device gets its certificate

1. A PC or Mac calls `/api/mqtt/v1/validate/clientcert` and shows its client certificate from area 2. nginx refuses the call without it.
   Phones call `clientcertios` or `clientcertand`, for them nginx asks for no client certificate.
2. plp-admin asks plp-core whether the pairing data of the device is valid (`pl.core.jwt`). If not, there is no certificate.
3. plp-admin signs with the MQTT intermediate. Windows and Android send a public key and get the certificate, their private key never leaves the
   device. For iOS and Mac plp-admin creates the key pair and sends it as PKCS#12 with a random password; it does not keep a copy.
4. plp-admin writes serial number, device ID, system and end date to its database (table `device_certs`), without any key.
5. The device uses the certificate for Mosquitto. The broker also asks for user name and password.
   plp-admin itself does not check the certificate of the broker (`ACCEPT_ALL_CERTS` in `MqttService`).

A SmartCard is fetched with `/api/mqtt/v1/validate/smartcard` and the token from the QR code, see
[SmartCard certificates](../README.md#smartcard-certificates). Phones have no client certificate of area 2, so nginx has a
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
  **Certificates** with a name and a password. It is downloaded; plp-admin keeps no copy and no list of them.
- **SmartCard:** revoking works without the key, but the revocation list is only written when the key is entered. Until then Windows
  accepts the card. The page says so.

For the root keys and the API CA the page also shows the command that deletes the file. The root of area 5 is not checked, plp-admin
does not know where it is.

## Renewing

| Area | What | How |
|---|---|---|
| 1 | server certificate | automatically |
| 2 | intermediate | `cd PKI/clients-api && ./make_intermediate.sh <root key file>`, then `systemctl reload nginx` |
| 3 | intermediate | `cd PKI/clients-mqtt && ./make_intermediate.sh 8883 <root key file>`, then `systemctl restart mosquitto` |
| 5 | intermediate, cards | `scripts/smartcard`, **Issue new certificate…** |

Run the commands as root on the server. `<root key file>` is the copy of `root.*.key`, for example on a USB stick; the script asks
for its password. Name and key of the intermediate stay the same, only the end date changes: **no device needs a new certificate.**
The previous file is kept next to it with the date in its name. The page **Certificate Authorities** shows the command in the last 90 days.

The certificates below the intermediate have an end date of their own. Those of the devices are replaced when the device requests a
new one.

If the key of an intermediate has fallen into the wrong hands, move `ca.intermediate.*.key` and `.pem` of the area away and run the same
command. It then creates a new key, and all certificates signed with the old one are refused. After that: a new `.p12` in area 2
(`make_client.sh <password>` or the page **Certificates**); `make_client.sh 8883`, the plp-admin installer (it sets the file permissions) and new
certificates for all devices in area 3.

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

## Revoking

| Area | How |
|---|---|
| 1 | certbot (`certbot revoke`) |
| 2 | not possible for a single certificate, only with a new intermediate key |
| 4 | not possible for a single certificate, only with a new CA |
| 3 | not possible for a single device, only with a new intermediate key |
| 5 | **Revoke** in the admin UI, plp-admin writes the revocation list |

Then all devices of this area need new certificates, see [Renewing](#renewing). When moving to a new CA for another reason, Mosquitto
can trust the old and the new one at the same time (one link per CA in `client-ca.8883.d`), so the devices can move one after the
other.

## The pages in plp-admin

**Certificate Authorities** (`/admin/authority`):

- the CAs of the areas 2 and 3 (`ca.*.pem` in `ca.directory`) and 5 (`ca.cert`, `ca.chain`), with their issuer and end date,
- their private keys, see [above](#private-keys-of-the-cas).

**Certificates** (`/admin/certificate`):

- a form for a new `.p12`,
- the certificate plp-admin uses for the broker,
- the certificates issued to devices, with a search for device ID and serial number. Certificates issued by plp-admin 1.0.6 and
  earlier are not in the list. The end date is the one of the CA if the CA ends first.

The last 90 days before the end are marked, for an intermediate of the areas 2 and 3 with the command that renews it.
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

## Terms

| Term | Meaning |
|---|---|
| CA | signs certificates. Its certificate is public, its key is the secret. |
| Root | CA at the top, signed by itself. Whoever checks certificates trusts it. |
| Intermediate | CA signed by a root. It signs the daily certificates, so the root key can stay offline. |
| Client certificate, mTLS | not only the server shows a certificate, the device does too. |
| PKCS#12, `.p12` | one file with certificate and private key, protected by a password. |
| CRL | list of the revoked certificates, signed by the CA. |

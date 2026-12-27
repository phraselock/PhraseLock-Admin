# Certificates: who signs what, who checks it, where it lives

One page for all certificates of a PhraseLock installation: the server (PLPServer from PhraseLock-Bridge with
plp-admin), the optional proxy and the optional SmartCard logon. It describes the current state.

`<domain>` is the public name of the server, `<proxy>` that of the proxy.

## Overview

There are five separate areas. A certificate of one area is worth nothing in another.

| # | Area | Proves | Signed by | Checked by | Structure |
|---|---|---|---|---|---|
| 1 | Server | the server to phones and PCs | Let's Encrypt | phones, PCs | public CA |
| 2 | API | a PC or browser to the server | API CA | nginx, port 443 | one CA, no intermediate |
| 3 | MQTT | a phone, a PC or plp-admin to the broker | MQTT CA | Mosquitto, port 8883 | one CA, no intermediate |
| 4 | Proxy tunnel | proxy and server to each other | proxy CA | frps and frpc | one CA, no intermediate |
| 5 | SmartCard | a user to the Windows domain | SmartCard CA | domain controller, Windows | root + intermediate |

```mermaid
flowchart LR
  LE["Let's Encrypt"] --> SRV["server certificate<br/>nginx, Mosquitto"]
  API["API CA"] --> P12["client certificate .p12<br/>PC, Mac, browser"]
  MQ["MQTT CA"] --> DEV["device certificates<br/>phones, PCs"]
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
| 2 | API CA | `clients-api/make_ca.sh` | installation, once | 10 years |
| 2 | client certificate `.p12` | `clients-api/make_client.sh` | installation, once | 10 years |
| 3 | MQTT CA | `clients-mqtt/make_ca.sh 8883` | installation, once | 10 years |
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
ends with the MQTT CA after at most 10 years.

The scripts of the areas 2 to 4 belong to [PhraseLock-Bridge](https://github.com/phraselock/PhraseLock-Bridge)
(`PLPServer/pki-scripts`, `PLPProxyServer/pki-scripts`), those of area 5 to this repository.

## Where the files are

`/opt/phraselock/pki-scripts` is `PKI`, `/opt/phraselock/admin` is `ADMIN`. The private keys are the files to protect.

| Area | File | Path | Read by |
|---|---|---|---|
| 1 | certificate and key | `/etc/letsencrypt/live/<domain>/` | nginx through links in `/etc/nginx/certs`, Mosquitto through a copy in `/etc/mosquitto/certs` |
| 2 | CA certificate | `PKI/clients-api/CA/ca.<domain>.pem` | nginx, link `/etc/nginx/certs/ca.client.pem`; plp-admin, only to show it |
| 2 | **CA key** | `PKI/clients-api/CA/ca.<domain>.key` | `make_client.sh` |
| 2 | `.p12` for PC, Mac, browser | `PKI/clients-api/<domain>/<domain>.p12` | copied by hand to the PC |
| 3 | CA certificate | `PKI/clients-mqtt/CA/ca.mqtt_8883.pem` | Mosquitto, link in `/etc/mosquitto/client-ca.8883.d`; plp-admin |
| 3 | **CA key** | `PKI/clients-mqtt/CA/ca.mqtt_8883.key` | plp-admin, link in `ADMIN/certs/CA/service` (`ca.directory`) |
| 3 | certificate and key of plp-admin | `PKI/clients-mqtt/mqtt_8883/` | plp-admin, links in `ADMIN/certs` (`tls.client.cert`, `tls.client.key`) |
| 3 | keys of the devices | on the device only | the device |
| 4 | CA, frps and frpc certificates | proxy: `/opt/phraselock/pki-scripts-proxy/server/` | frps, links in `/etc/frp/certs` |
| 4 | frpc certificate and key | server: `/etc/frp/certs/` | frpc, copied by hand from the proxy |
| 5 | **root key** | not on the server, keep it offline | `ca-create-intermediate.sh` |
| 5 | intermediate certificate and **key** | `ADMIN/certs/CA/smartcard/` (`ca.cert`, `ca.key`, `ca.chain`) | plp-admin |
| 5 | card certificates and **their keys** | `phraselock.db`, table `smartcard_certs` | plp-admin |
| 5 | revocation list | `card.crl.file` and the same name with `.pem` | domain controller, Windows |

The CA folders of the areas 2 to 4 also hold the CA key a second time as `*.pkcs8.key`.

## How a device gets its certificate

1. A PC or Mac calls `/api/mqtt/v1/validate/clientcert` and shows its client certificate from area 2. nginx refuses the call without it.
   Phones call `clientcertios` or `clientcertand`, for them nginx asks for no client certificate.
2. plp-admin asks plp-core whether the pairing data of the device is valid (`pl.core.jwt`). If not, there is no certificate.
3. plp-admin signs with the MQTT CA. Windows and Android send a public key and get the certificate, their private key never leaves the
   device. For iOS and Mac plp-admin creates the key pair and sends it as PKCS#12 with a random password; it does not keep a copy.
4. plp-admin writes serial number, device ID, system and end date to its database (table `device_certs`), without any key.
5. The device uses the certificate for Mosquitto. The broker also asks for user name and password.
   plp-admin itself does not check the certificate of the broker (`ACCEPT_ALL_CERTS` in `MqttService`).

A SmartCard is fetched with `/api/mqtt/v1/validate/smartcard` and the token from the QR code, see
[SmartCard certificates](../README.md#smartcard-certificates). Phones have no client certificate of area 2, so nginx has a
`location` of its own for this path, like the one for `clientcertios`; pairing check and token protect it. Without that
`location` (servers installed with PhraseLock-Bridge up to v0.3.0) the phone gets 403.

## Revoking

| Area | How |
|---|---|
| 1 | certbot (`certbot revoke`) |
| 2, 4 | not possible for a single certificate, only with a new CA |
| 3 | not possible for a single device, only with a new CA |
| 5 | **Revoke** in the admin UI, plp-admin writes the revocation list |

A new CA means that all devices of this area need new certificates. Mosquitto can trust the old and the new CA at the same time
(one link per CA in `client-ca.8883.d`), so the devices can move one after the other.

## The page Certificates

`/admin/certificate` in plp-admin shows, without changing anything:

- the CAs of the areas 2 and 3 (`ca.*.pem` in `ca.directory`) and 5 (`ca.cert`, `ca.chain`), with their issuer and end date,
- the certificate plp-admin uses for the broker,
- the certificates issued to devices, with a search for device ID and serial number. Certificates issued by plp-admin 1.0.6 and
  earlier are not in the list. The end date is the one of the CA if the CA ends first.

The last 90 days before the end are marked. Not shown: the server certificate (area 1) and the proxy (area 4).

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
openssl verify -CAfile /opt/phraselock/pki-scripts/clients-mqtt/CA/ca.mqtt_8883.pem /opt/phraselock/admin/certs/mqtt_8883.crt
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

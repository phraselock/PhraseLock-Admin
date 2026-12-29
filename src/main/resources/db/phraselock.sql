-- Tables of plp-admin for SQLite (DBSqlite), version 12.
-- A new database is created from this file. If something changes here, raise CURRENT_DB_VERSION in DBSqlite and add the
-- step from the previous version to DBSqlite.migrate(), so that existing databases get the same change.
-- Statements are separated by a line that contains only a semicolon.

-- The persons. archived_at is set: the person and everything that belongs to it is hidden and cannot sign in with FIDO.
-- admin = 1: may sign in to the admin UI with a FIDO key.
-- webauthn_id: user ID (hex) on the FIDO keys of the person, created with the first registration code and never changed.
-- reg_token: open registration code for a FIDO key.
CREATE TABLE users (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  name        TEXT NOT NULL,
  email       TEXT UNIQUE COLLATE NOCASE,
  created_at  TEXT NOT NULL,
  updated_at  TEXT NOT NULL,
  archived_at TEXT,
  admin       INTEGER NOT NULL DEFAULT 0,
  webauthn_id TEXT,
  reg_token   TEXT
)
;
CREATE UNIQUE INDEX users_idx01 ON users (webauthn_id)
;
-- SmartCards
CREATE TABLE smartcard_users (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  name       TEXT NOT NULL,
  username   TEXT NOT NULL UNIQUE,
  email      TEXT NOT NULL,
  domain     TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  user_id    INTEGER REFERENCES users (id) ON DELETE RESTRICT
)
;
-- Certificates of the SmartCards with their private keys (key_pem, encrypted if there is a row in key_encryption). The CRL is derived from the rows with status 'revoked'.
CREATE TABLE smartcard_certs (
  serial_hex   TEXT PRIMARY KEY,
  smartcard_id INTEGER NOT NULL REFERENCES smartcard_users (id) ON DELETE RESTRICT,
  upn          TEXT NOT NULL,
  issued_at    TEXT NOT NULL,
  not_after    TEXT NOT NULL,
  status       TEXT NOT NULL DEFAULT 'active',
  revoked_at   TEXT,
  key_pem      TEXT,
  cert_pem     TEXT,
  guid         TEXT
)
;
CREATE INDEX smartcard_certs_idx01 ON smartcard_certs (smartcard_id)
;
-- Encryption of the private keys, one row or none. wrapped_key: the AES key, encrypted with the password (Argon2id).
CREATE TABLE key_encryption (
  id          INTEGER PRIMARY KEY CHECK (id = 1),
  salt        TEXT NOT NULL,
  memory_kb   INTEGER NOT NULL,
  iterations  INTEGER NOT NULL,
  parallelism INTEGER NOT NULL,
  wrapped_key TEXT NOT NULL,
  changed_at  TEXT NOT NULL
)
;
-- The phones and PCs that have a certificate. dev_id: sent by the device. name: given by the administrator, or empty.
-- os: win, linux, apple, ios, android. blocked_at: since when the device is blocked, empty if it is not.
-- licence_number: licence of a PC (win, linux, apple), sent by plp-core; empty for phones and until the next request of the PC.
CREATE TABLE devices (
  id             INTEGER PRIMARY KEY AUTOINCREMENT,
  dev_id         TEXT NOT NULL UNIQUE,
  name           TEXT,
  os             TEXT NOT NULL,
  created_at     TEXT NOT NULL,
  updated_at     TEXT NOT NULL,
  blocked_at     TEXT,
  licence_number TEXT
)
;
-- Certificates of the devices for the MQTT broker, without private keys. cert_pem: the certificate, it is delivered again at the
-- next request of the device; empty if the device gets a new one then.
-- port: the CA of this broker port has signed. not_after: end of the certificate, at the latest the end of the CA.
CREATE TABLE device_certs (
  serial_hex TEXT PRIMARY KEY,
  device_id  INTEGER NOT NULL REFERENCES devices (id) ON DELETE RESTRICT,
  port       TEXT NOT NULL,
  issued_at  TEXT NOT NULL,
  not_after  TEXT NOT NULL,
  cert_pem   TEXT
)
;
CREATE INDEX device_certs_idx01 ON device_certs (device_id)
;
-- KeePass users
CREATE TABLE keepass_users (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  name       TEXT NOT NULL,
  email      TEXT NOT NULL UNIQUE,
  qr_label   TEXT NOT NULL DEFAULT '',
  tags       TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  user_id    INTEGER REFERENCES users (id) ON DELETE RESTRICT
)
;
-- Public keys of the phones for the KeePass sync
CREATE TABLE peer_config (
  peer   TEXT PRIMARY KEY,
  config TEXT NOT NULL
)
;
-- FIDO: registered keys
CREATE TABLE credentials (
  id                INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id           INTEGER NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
  display_name      TEXT DEFAULT NULL,
  domain            TEXT DEFAULT NULL,
  credential_id     TEXT NOT NULL UNIQUE,
  credential_Record TEXT DEFAULT NULL,
  public_key        TEXT DEFAULT NULL,
  signature_counter INTEGER DEFAULT 0,
  discoverable      INTEGER DEFAULT 0,
  created_at        INTEGER DEFAULT (unixepoch()),
  authenticator     TEXT DEFAULT NULL
)
;
CREATE INDEX credentials_idx01 ON credentials (user_id)
;
-- Sessions of the admin UI, id: SHA-256 of the session id. user_id is null: signed in with the token. Time in seconds.
CREATE TABLE admin_sessions (
  id         TEXT PRIMARY KEY,
  user_id    INTEGER REFERENCES users (id) ON DELETE CASCADE,
  expires_at INTEGER NOT NULL
)

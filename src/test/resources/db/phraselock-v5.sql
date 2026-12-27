-- Tables of plp-admin for SQLite (DBSqlite), version 5.
-- A new database is created from this file. If something changes here, raise CURRENT_DB_VERSION in DBSqlite and add the
-- step from the previous version to DBSqlite.migrate(), so that existing databases get the same change.
-- Statements are separated by a line that contains only a semicolon.

-- The persons. archived_at is set: the person and everything that belongs to it is hidden and cannot sign in with FIDO.
-- admin = 1: may sign in to the admin UI with a FIDO key.
CREATE TABLE users (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  name        TEXT NOT NULL,
  email       TEXT UNIQUE COLLATE NOCASE,
  created_at  TEXT NOT NULL,
  updated_at  TEXT NOT NULL,
  archived_at TEXT,
  admin       INTEGER NOT NULL DEFAULT 0
)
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
-- Tokens of the SmartCard QR codes, token: SHA-256 of the token (times in milliseconds)
CREATE TABLE smartcard_tokens (
  token      TEXT PRIMARY KEY,
  serial_hex TEXT NOT NULL REFERENCES smartcard_certs (serial_hex) ON DELETE CASCADE,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  used_at    INTEGER
)
;
-- Certificates issued to phones and PCs for the MQTT broker, without private keys. os: win, apple, ios, android.
-- port: the CA of this broker port has signed. not_after: end of the certificate, at the latest the end of the CA.
CREATE TABLE device_certs (
  serial_hex TEXT PRIMARY KEY,
  dev_id     TEXT NOT NULL,
  os         TEXT NOT NULL,
  port       TEXT NOT NULL,
  issued_at  TEXT NOT NULL,
  not_after  TEXT NOT NULL
)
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
-- FIDO: fixed WebAuthn user ID (hex) and registration code of a person.
-- Goes with the person, unless there are keys: these refer to it with RESTRICT.
CREATE TABLE pending_users (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  person_id  INTEGER NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
  user_id    TEXT NOT NULL UNIQUE,
  reg_token  TEXT NOT NULL,
  created_at INTEGER DEFAULT (unixepoch()),
  used       INTEGER DEFAULT 0
)
;
-- FIDO: registered keys
CREATE TABLE credentials (
  id                INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id           TEXT NOT NULL REFERENCES pending_users (user_id) ON DELETE RESTRICT,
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
-- FIDO: login sessions, id: SHA-256 of the session id
CREATE TABLE sessions (
  id         TEXT PRIMARY KEY,
  user_id    TEXT NOT NULL REFERENCES pending_users (user_id) ON DELETE CASCADE,
  created_at INTEGER DEFAULT (unixepoch())
)
;
-- Sessions of the admin UI, id: SHA-256 of the session id. user_id is null: signed in with the token. Time in seconds.
CREATE TABLE admin_sessions (
  id         TEXT PRIMARY KEY,
  user_id    INTEGER REFERENCES users (id) ON DELETE CASCADE,
  expires_at INTEGER NOT NULL
)
;
-- Earlier databases that have been taken over into this one: 'plp-admin', 'plp-fido2'
CREATE TABLE imported (
  program     TEXT PRIMARY KEY,
  imported_at TEXT NOT NULL
)

package plp.lib;

import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.util.Date;
import java.util.List;

/**
 * All accesses of plp-admin to its database, without any SQL. DBSqlite implements them for SQLite.
 * <p>
 * To connect another database, write a class with the same methods (for example DBPostgres) and add it to DBFactory;
 * nothing else in the program has to change. The program reaches the data through UserStore, SmartCardUserStore,
 * SmartCardCertStore, DeviceStore, DeviceCertStore, KeePassUserStore, PeerConfigStore, PendingUserDao, CredentialDao,
 * DatabaseStore and AdminSessionDao, which call the methods here.
 * <p>
 * Every implementation has to guarantee: a person, a SmartCard and a FIDO user cannot be deleted while something refers
 * to them (the delete methods return false or throw), emails of persons are unique regardless of upper and lower case.
 */
public interface DB
{
  // ── Persons (UserStore) ───────────────────────────────────────────────────

  /** Returns the id. email may be null or empty. */
  int createUser(String name, String email) throws SQLException;
  boolean updateUser(int id, String name, String email) throws SQLException;

  /** Persons sorted by name. The search methods here ignore upper and lower case, an empty search finds everything. */
  Found<UserStore.Listed> searchUsers(String search, boolean archived, int limit) throws SQLException;
  int countArchivedUsers() throws SQLException;
  UserStore.User findUserById(int id) throws SQLException;
  UserStore.User findUserByEmail(String email) throws SQLException;
  UserStore.References references(int userId) throws SQLException;

  /** May the person sign in to the admin UI? In one transaction: false also ends the sessions of the admin UI. */
  boolean setUserAdmin(int id, boolean admin) throws SQLException;

  /** In one transaction: sets the archive date, removes an open registration code and the sessions of the admin UI. */
  boolean archiveUser(int id) throws SQLException;
  boolean restoreUser(int id) throws SQLException;
  boolean deleteUser(int id) throws SQLException;

  // ── SmartCards (SmartCardUserStore) ───────────────────────────────────────

  /** Inserts (id 0) or updates an entry. Returns the id, or -1 if there is no entry with this id. */
  int saveSmartCard(int id, String name, String username, String email, String domain) throws SQLException;

  /** Sorted by name, without the SmartCards of archived persons. unassigned: only those that belong to nobody. */
  Found<SmartCardUserStore.User> searchSmartCards(String search, boolean unassigned, int limit) throws SQLException;
  List<SmartCardUserStore.User> findSmartCardsByUser(int userId) throws SQLException;
  SmartCardUserStore.User findSmartCardById(int id) throws SQLException;
  SmartCardUserStore.User findSmartCardByUsername(String username) throws SQLException;
  boolean assignSmartCard(int id, Integer userId) throws SQLException;
  boolean deleteSmartCard(int id) throws SQLException;

  // ── Certificates and private keys of the SmartCards (SmartCardCertStore) ──

  /** username: SmartCard the certificate belongs to. */
  void addCert(String serialHex, String username, String upn, Date notAfter, String keyPem, String certPem, String guid) throws SQLException;
  List<SmartCardCertStore.Cert> findCertsByUsername(String username) throws SQLException;
  List<SmartCardCertStore.Cert> findRevokedCerts() throws SQLException;
  SmartCardCertStore.Cert findCertBySerial(String serialHex) throws SQLException;

  /** Null if there is no private key (any more). */
  SmartCardCertStore.KeyCert findKeyCert(String serialHex) throws SQLException;
  void setCertRevoked(String serialHex, boolean revoked) throws SQLException;

  /** Deletes the certificate only if it is revoked. */
  boolean deleteRevokedCert(String serialHex) throws SQLException;
  boolean removeCertKey(String serialHex) throws SQLException;

  // ── Encryption of these private keys (KeyProtection) ──────────────────────

  /** salt and the next three values: how the password becomes a key. wrappedKey: the AES key, encrypted with it. */
  record KeyEncryption(String salt, int memoryKb, int iterations, int parallelism, String wrappedKey, String changedAt) {}

  /** Returns the new content for a stored private key. */
  interface KeyConverter
  {
    String convert(String serialHex, String stored) throws GeneralSecurityException;
  }

  int countCertKeys() throws SQLException;

  /** Null if the private keys are not encrypted. */
  KeyEncryption findKeyEncryption() throws SQLException;

  /** In one transaction: converts all private keys and stores the entry. */
  void replaceKeyEncryption(KeyEncryption entry, KeyConverter converter) throws SQLException, GeneralSecurityException;

  /** In one transaction: deletes the entry and all private keys. */
  void deleteKeyEncryption() throws SQLException;

  /** Afterwards the files of the database contain nothing that has been deleted or replaced. */
  void removeDeletedData() throws SQLException;

  // ── Phones and PCs with their certificates for the MQTT broker (DeviceStore, DeviceCertStore) ──

  /** Those with a name first, then the newest first; the search covers name, device ID, licence number and serial numbers. */
  Found<DeviceStore.Device> searchDevices(String search, int limit) throws SQLException;
  DeviceStore.Device findDevice(int id) throws SQLException;
  boolean renameDevice(int id, String name) throws SQLException;

  /** From the answer of plp-core at each request of a PC. */
  void setDeviceLicenceNumber(String devId, String licenceNumber) throws SQLException;

  /** False if there is no such device or nothing changes. */
  boolean setDeviceBlocked(int id, boolean blocked) throws SQLException;

  /** Upper and lower case in the device ID make no difference. */
  boolean isDeviceBlocked(String devId) throws SQLException;

  /** The certificates of the blocked devices that the CA of this broker port has signed. */
  List<DeviceCertStore.Revoked> revokedDeviceCerts(String port) throws SQLException;

  /** Creates the device if the device ID is not known yet. certPem: null if the certificate cannot be delivered again. */
  void addDeviceCert(String serialHex, String devId, String os, String port, Date notAfter, String certPem) throws SQLException;

  /** Those that can be delivered again, the newest first. */
  List<DeviceCertStore.Stored> storedDeviceCerts(String devId, String port) throws SQLException;

  /** After a certificate was delivered again: the system of the device and the end of the CA may have changed. */
  void updateDeviceCert(String serialHex, String os, Date notAfter) throws SQLException;

  /** False if the device has no certificate that would be delivered again. */
  boolean renewDeviceCerts(int deviceId) throws SQLException;

  /**
   * Not the newest one, the device probably uses it, and none of a blocked device: they have to stay in the revocation list.
   * False if nothing was deleted.
   */
  boolean deleteDeviceCert(int deviceId, String serialHex) throws SQLException;

  /** The newest first. */
  List<DeviceCertStore.Cert> deviceCerts(int deviceId) throws SQLException;

  // ── KeePass users (KeePassUserStore) ──────────────────────────────────────

  /** Inserts (id 0) or updates an entry. Returns the id, or -1 if there is no entry with this id. */
  int saveKeePassUser(int id, String name, String email, String qrLabel, String tags) throws SQLException;

  /** Sorted by name, without the entries of archived persons. unassigned: only those that belong to nobody. */
  Found<KeePassUserStore.User> searchKeePassUsers(String search, boolean unassigned, int limit) throws SQLException;
  List<KeePassUserStore.User> findKeePassUsersByUser(int userId) throws SQLException;
  KeePassUserStore.User findKeePassUserByEmail(String email) throws SQLException;
  KeePassUserStore.User findKeePassUserById(int id) throws SQLException;
  boolean assignKeePassUser(int id, Integer userId) throws SQLException;
  boolean deleteKeePassUser(int id) throws SQLException;

  // ── Public keys of the phones for the KeePass sync (PeerConfigStore) ─

  void writePeerConfig(String peer, String config) throws SQLException;
  String readPeerConfig(String peer) throws SQLException;

  /** Sorted by peer; the search covers device ID and name of the device. */
  Found<PeerConfigStore.Peer> searchPeerConfigs(String search, int limit) throws SQLException;
  void deletePeerConfig(String peer) throws SQLException;

  // ── FIDO: WebAuthn user ID and registration code of a person (PendingUserDao) ──

  /** Persons sorted by name, also those without a code, but not the archived ones. */
  Found<PendingUserDao.PendingUser> searchPendingUsers(String search, int limit) throws SQLException;
  PendingUserDao.PendingUser findPendingUserById(int userId) throws SQLException;
  PendingUserDao.PendingUser findPendingUserByEmail(String email) throws SQLException;

  /**
   * Sets a new code. webAuthnUserId is only used for the first code of a person and stays the same afterwards.
   * Returns false for a person without an email or an archived one.
   */
  boolean setRegToken(int userId, String webAuthnUserId, String token) throws SQLException;
  void deleteRegToken(int userId) throws SQLException;

  /** True if this is the open code and the person is not archived. */
  boolean isValidRegToken(String email, String token) throws SQLException;

  // ── FIDO: registered keys (CredentialDao) ─────────────────────────────────

  /** Throws if there is no person with this ID or the key is already registered. */
  void addCredential(String webAuthnUserId, String displayName, String domain, String credentialId, String credentialRecord,
                     String publicKey, long signCounter, String authenticator) throws SQLException;
  List<CredentialDao.CredentialSummary> findCredentials(String webAuthnUserId) throws SQLException;

  /** For the login: null if the key belongs to an archived person. */
  CredentialDao.StoredCredential findCredential(String credentialId) throws SQLException;

  /** For the login session: null if the person is archived. */
  CredentialDao.UserInfo findUserInfo(String webAuthnUserId) throws SQLException;
  void updateSignatureCounter(String credentialId, long counter) throws SQLException;
  void updateCredentialName(int id, String displayName) throws SQLException;
  void deleteCredential(int id) throws SQLException;

  // ── Admin UI: administrators and their sessions (AdminSessionDao) ─────────

  /** True if there is an administrator with a FIDO key who is not archived. */
  boolean hasAdminKey() throws SQLException;

  /** Id of the person, null if it is no administrator or archived. */
  Integer findAdminId(String webAuthnUserId) throws SQLException;

  /** In one transaction: deletes the expired sessions, then stores the new one. userId null: signed in with the token. Times in seconds. */
  void addAdminSession(String sessionHash, Integer userId, long now, long expiresAt) throws SQLException;

  /** Null if the session is unknown or expired, or the person is no administrator any more or archived. */
  AdminSessionDao.Session findAdminSession(String sessionHash, long now) throws SQLException;
  void deleteAdminSession(String sessionHash) throws SQLException;

  // ── The database itself (DatabaseStore) ───────────────────────────────────

  DatabaseStore.Info info() throws SQLException;
  List<DatabaseStore.Table> tables() throws SQLException;

  /** table and filter: from tables(). filter null: all rows. */
  Found<List<String>> rows(DatabaseStore.Table table, DatabaseStore.Column filter, String value, int offset, int limit) throws SQLException;
}

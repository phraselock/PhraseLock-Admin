package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.util.List;

/**
 * Register of issued SmartCard certificates with their private keys, which KeyProtection encrypts and decrypts.
 * The CRL is derived from the rows with status 'revoked'.
 */
public class SmartCardCertStore
{
  public static final String ACTIVE  = "active";
  public static final String REVOKED = "revoked";

  public record Cert(String serialHex, String username, String upn, String issuedAt,
                     String notAfter, String status, String revokedAt, boolean deliverable, String guid,
                     String keyInfo) {}

  /** Private key (PKCS#8 PEM) and certificate (PEM) kept for building the PKCS#12. */
  public record KeyCert(String keyPem, String certPem) {}

  private static SmartCardCertStore instance;

  public static synchronized SmartCardCertStore getInstance()
  {
    if (instance == null) instance = new SmartCardCertStore();
    return instance;
  }

  private SmartCardCertStore() {}

  /** Throws if the certificate cannot be stored, for example because the private keys are locked. */
  public void add(String serialHex, String username, String upn, java.util.Date notAfter,
                  String keyPem, String certPem, String guid) throws SQLException, GeneralSecurityException
  {
    KeyProtection protection = KeyProtection.getInstance();
    synchronized (protection)
    {
      db().addCert(serialHex, username, upn, notAfter, protection.toStored(serialHex, keyPem), certPem, guid);
    }
  }

  public List<Cert> findByUsername(String username)
  {
    try { return db().findCertsByUsername(username); }
    catch (SQLException e) { Log.e("[SmartCardCertStore] findByUsername: " + e.getMessage()); return List.of(); }
  }

  public List<Cert> findRevoked()
  {
    try { return db().findRevokedCerts(); }
    catch (SQLException e) { Log.e("[SmartCardCertStore] findRevoked: " + e.getMessage()); return List.of(); }
  }

  public void setRevoked(String serialHex, boolean revoked)
  {
    try { db().setCertRevoked(serialHex, revoked); }
    catch (SQLException e) { Log.e("[SmartCardCertStore] setRevoked: " + e.getMessage()); }
  }

  /**
   * Deletes a revoked certificate (row, key and certificate). Only rows with status 'revoked' are deleted. The CRL is derived from
   * these rows, so its entry for the serial disappears with the row: the caller rewrites the CRL afterwards.
   * Returns true if a row was deleted.
   */
  public boolean deleteRevoked(String serialHex)
  {
    try { return db().deleteRevokedCert(serialHex); }
    catch (SQLException e) { Log.e("[SmartCardCertStore] deleteRevoked: " + e.getMessage()); return false; }
  }

  /**
   * Removes the stored private key of a certificate; the certificate itself stays for the list
   * and the CRL. Afterwards QR code and P12 are no longer available for it.
   */
  public boolean removeKey(String serialHex)
  {
    try { return db().removeCertKey(serialHex); }
    catch (SQLException e) { Log.e("[SmartCardCertStore] removeKey: " + e.getMessage()); return false; }
  }

  public Cert findBySerial(String serialHex)
  {
    try { return db().findCertBySerial(serialHex); }
    catch (SQLException e) { Log.e("[SmartCardCertStore] findBySerial: " + e.getMessage()); return null; }
  }

  /** Returns the key and certificate, or null: there is no key (any more), or the private keys are locked. */
  public KeyCert getKeyCert(String serialHex)
  {
    KeyProtection protection = KeyProtection.getInstance();
    try
    {
      synchronized (protection)
      {
        KeyCert stored = db().findKeyCert(serialHex);
        return stored == null ? null : new KeyCert(protection.fromStored(serialHex, stored.keyPem()), stored.certPem());
      }
    }
    catch (SQLException | GeneralSecurityException e) { Log.e("[SmartCardCertStore] getKeyCert: " + e.getMessage()); return null; }
  }

  /** Key type and length of the certificate's public key for the admin list, for example "RSA 3072" or "EC 256"; "–" if unknown. */
  static String keyInfo(String certPem)
  {
    if (certPem == null || certPem.isBlank()) return "–";
    try
    {
      java.security.cert.X509Certificate x = (java.security.cert.X509Certificate)
        java.security.cert.CertificateFactory.getInstance("X.509")
          .generateCertificate(new java.io.ByteArrayInputStream(certPem.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
      java.security.PublicKey k = x.getPublicKey();
      if (k instanceof java.security.interfaces.RSAPublicKey r) return "RSA " + r.getModulus().bitLength();
      if (k instanceof java.security.interfaces.ECPublicKey e) return "EC " + e.getParams().getCurve().getField().getFieldSize();
      return k.getAlgorithm();
    }
    catch (Exception e) { return "–"; }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}

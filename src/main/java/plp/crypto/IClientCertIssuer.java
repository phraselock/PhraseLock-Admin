package plp.crypto;

import java.util.Date;

/**
 * Issues client certificates against the customer-provided CA
 * (ca.intermediate.mqtt_&lt;port&gt;.pem/.key from the blueprint's certs/CA directory).
 * Implementations replace the make_*.sh / openssl shell scripts.
 */
public interface IClientCertIssuer
{
  /** notAfter: when the certificate stops being accepted, at the latest the end of the CA. */
  record CertResult(String serialNr, String certB64, Date notAfter) {}

  /** pkcs12Hex: PKCS#12 with key and certificate, hex-encoded. notAfter: as above. */
  record Pkcs12Result(String serialNr, String pkcs12Hex, Date notAfter) {}

  /**
   * Port of createPrimeMQTTClientCert(): signs a client certificate for a
   * public key supplied by the device (win/android).
   */
  CertResult issueFromPublicKey(byte[] publicKeyPem, String port, String defaultMode) throws Exception;

  /**
   * Port of createOrgClientCertNoFiles(): generates a fresh key pair, signs
   * a client certificate and returns a PKCS12 (hex-encoded) protected with
   * the given password (apple).
   */
  Pkcs12Result issuePkcs12(String password, String port, String defaultMode) throws Exception;

  /**
   * Port of createOrgClientCertNoFilesMD(): like issuePkcs12, but with a
   * dynamic extended-key-usage OID (ios).
   */
  Pkcs12Result issuePkcs12WithEku(String password, String port, String defaultMode, String ekuOid) throws Exception;
}

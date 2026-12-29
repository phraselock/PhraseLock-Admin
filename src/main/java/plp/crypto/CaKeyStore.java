package plp.crypto;

import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.openssl.PEMEncryptedKeyPair;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8DecryptorProviderBuilder;
import org.bouncycastle.openssl.jcajce.JcePEMDecryptorProviderBuilder;
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo;

import java.io.FileReader;
import java.io.IOException;
import java.io.StringReader;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

/**
 * The CA the customer provides for signing client certificates, loaded from
 * ca.intermediate.mqtt_&lt;port&gt;.pem / .key (same files used for MQTT mTLS), on older
 * servers with a single CA from ca.mqtt_&lt;port&gt;.pem / .key.
 */
public record CaKeyStore(X509Certificate certificate, PrivateKey privateKey)
{
  /** Start of the file names, followed by the name of the CA and its ending. */
  static final String SINGLE_START       = "ca.";
  static final String INTERMEDIATE_START = "ca.intermediate.";
  static final String CERTIFICATE_END    = ".pem";
  static final String KEY_END            = ".key";

  /** Name of the MQTT CA, followed by the port. */
  static final String MQTT_NAME = "mqtt_";

  public static CaKeyStore loadForPort(String caDirectory, String port) throws IOException, CertificateException
  {
    String start = startForPort(caDirectory, port);
    return load(java.nio.file.Path.of(caDirectory, start + MQTT_NAME + port + CERTIFICATE_END),
      java.nio.file.Path.of(caDirectory, start + MQTT_NAME + port + KEY_END));
  }

  /** Only the certificate, the private key is not needed for it. */
  static X509Certificate certificateForPort(String caDirectory, String port) throws IOException, CertificateException
  {
    return readCertificate(java.nio.file.Path.of(caDirectory, startForPort(caDirectory, port) + MQTT_NAME + port + CERTIFICATE_END).toString());
  }

  private static String startForPort(String caDirectory, String port)
  {
    return java.nio.file.Files.exists(java.nio.file.Path.of(caDirectory, INTERMEDIATE_START + MQTT_NAME + port + CERTIFICATE_END))
      ? INTERMEDIATE_START : SINGLE_START;
  }

  /** With the key that was entered on the page Certificate Authorities, otherwise the one from the file. */
  public static CaKeyStore load(java.nio.file.Path certPath, java.nio.file.Path keyPath) throws IOException, CertificateException
  {
    X509Certificate cert = readCertificate(certPath.toString());
    PrivateKey entered = HandedKeys.of(cert);
    return new CaKeyStore(cert, entered != null ? entered : readPrivateKey(keyPath.toString()));
  }

  static X509Certificate readCertificate(String path) throws IOException, CertificateException
  {
    try (PEMParser parser = new PEMParser(new FileReader(path)))
    {
      X509CertificateHolder holder = (X509CertificateHolder) parser.readObject();
      return new JcaX509CertificateConverter().setProvider("BC").getCertificate(holder);
    }
  }

  static PrivateKey readPrivateKey(String path) throws IOException
  {
    try (PEMParser parser = new PEMParser(new FileReader(path)))
    {
      PrivateKey key = toPrivateKey(parser.readObject());
      if (key == null) throw new IOException("Unsupported CA key format: " + path);
      return key;
    }
  }

  /** Reads a private key in PEM format. password: only used if the key is encrypted. */
  public static PrivateKey parsePrivateKey(String pem, String password) throws Exception
  {
    try (PEMParser parser = new PEMParser(new StringReader(pem)))
    {
      Object obj;
      while ((obj = parser.readObject()) != null)   // openssl may write the curve before the key
      {
        if (obj instanceof PKCS8EncryptedPrivateKeyInfo encrypted)
          obj = encrypted.decryptPrivateKeyInfo(new JceOpenSSLPKCS8DecryptorProviderBuilder().setProvider("BC").build(password.toCharArray()));
        if (obj instanceof PEMEncryptedKeyPair encrypted)
          obj = encrypted.decryptKeyPair(new JcePEMDecryptorProviderBuilder().setProvider("BC").build(password.toCharArray()));
        PrivateKey key = toPrivateKey(obj);
        if (key != null) return key;
      }
      throw new IOException("No private key");
    }
  }

  /** null if it is something else. */
  private static PrivateKey toPrivateKey(Object pem) throws IOException
  {
    if (pem instanceof PEMKeyPair pemKeyPair)
    {
      return new JcaPEMKeyConverter().setProvider("BC").getKeyPair(pemKeyPair).getPrivate();
    }
    if (pem instanceof PrivateKeyInfo pkInfo)
    {
      return new JcaPEMKeyConverter().setProvider("BC").getPrivateKey(pkInfo);
    }
    return null;
  }

  /** The private key belongs to the certificate. */
  public boolean isPair()
  {
    try
    {
      byte[] test = {1};
      Signature signature = Signature.getInstance(certificate.getPublicKey().getAlgorithm().startsWith("EC") ? "SHA256withECDSA" : "SHA256withRSA", "BC");
      signature.initSign(privateKey);
      signature.update(test);
      byte[] signed = signature.sign();
      signature.initVerify(certificate.getPublicKey());   // with the certificate itself Java refuses a CA
      signature.update(test);
      return signature.verify(signed);
    }
    catch (GeneralSecurityException e)   // another type of key
    {
      return false;
    }
  }
}

package plp.support;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.Writer;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/** Creates CAs for the certificates of the SmartCards and of the devices. */
public final class TestCa
{
  private static final int      KEY_BITS = 2048;
  private static final Duration VALIDITY = Duration.ofDays(1);

  private TestCa() {}

  static void create(Path certFile, Path keyFile) throws Exception
  {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(KEY_BITS);
    KeyPair keys = generator.generateKeyPair();
    write(certFile, certificate("Test CA", keys.getPublic(), "Test CA", keys, VALIDITY));
    write(keyFile, keys.getPrivate());
  }

  /** From BC: JcaPEMWriter writes the private keys of Java without the public part, unlike openssl. */
  public static KeyPair ecKeys() throws Exception
  {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC", new BouncyCastleProvider());
    generator.initialize(new ECGenParameterSpec("secp256r1"));
    return generator.generateKeyPair();
  }

  /** CA certificate for name, signed with the keys of issuer; a root if both are the same. */
  public static X509CertificateHolder certificate(String name, PublicKey key, String issuer, KeyPair issuerKeys, Duration validity) throws Exception
  {
    Instant now = Instant.now();
    var builder = new JcaX509v3CertificateBuilder(new X500Name("CN=" + issuer), BigInteger.ONE, Date.from(now.minus(VALIDITY)),
      Date.from(now.plus(validity)), new X500Name("CN=" + name), key);
    builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
    builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
    String algorithm = issuerKeys.getPrivate().getAlgorithm().equals("RSA") ? "SHA256withRSA" : "SHA256withECDSA";
    return builder.build(new JcaContentSignerBuilder(algorithm).build(issuerKeys.getPrivate()));
  }

  /** Certificate of a device. purpose: OID of PhraseLock. */
  public static X509CertificateHolder deviceCertificate(PublicKey key, String purpose, String issuer, KeyPair issuerKeys, Duration validity) throws Exception
  {
    Instant now = Instant.now();
    var builder = new JcaX509v3CertificateBuilder(new X500Name("CN=" + issuer), BigInteger.TWO, Date.from(now),
      Date.from(now.plus(validity)), new X500Name("CN=device"), key);
    builder.addExtension(Extension.extendedKeyUsage, false,
      new ExtendedKeyUsage(new KeyPurposeId[]{KeyPurposeId.id_kp_clientAuth, KeyPurposeId.getInstance(new ASN1ObjectIdentifier(purpose))}));
    return builder.build(new JcaContentSignerBuilder("SHA256withECDSA").build(issuerKeys.getPrivate()));
  }

  /** Writes certificates or keys as PEM. */
  public static void write(Path file, Object... pem) throws Exception
  {
    try (Writer out = Files.newBufferedWriter(file); JcaPEMWriter writer = new JcaPEMWriter(out))
    {
      for (Object o : pem) writer.writeObject(o);
    }
  }
}

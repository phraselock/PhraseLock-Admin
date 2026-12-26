package plp.support;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.Writer;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/** Creates a CA for the certificates of the SmartCards. */
final class TestCa
{
  private static final int      KEY_BITS = 2048;
  private static final Duration VALIDITY = Duration.ofDays(1);

  private TestCa() {}

  static void create(Path certFile, Path keyFile) throws Exception
  {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(KEY_BITS);
    KeyPair keys = generator.generateKeyPair();
    X500Name name = new X500Name("CN=Test CA");
    Instant now = Instant.now();
    var builder = new JcaX509v3CertificateBuilder(name, BigInteger.ONE, Date.from(now.minus(VALIDITY)), Date.from(now.plus(VALIDITY)), name, keys.getPublic());
    builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
    write(certFile, builder.build(new JcaContentSignerBuilder("SHA256withRSA").build(keys.getPrivate())));
    write(keyFile, keys.getPrivate());
  }

  private static void write(Path file, Object pem) throws Exception
  {
    try (Writer out = Files.newBufferedWriter(file); JcaPEMWriter writer = new JcaPEMWriter(out))
    {
      writer.writeObject(pem);
    }
  }
}

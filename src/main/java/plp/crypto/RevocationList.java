package plp.crypto;

import com.ipoxo.plcore.lib.Log;
import org.bouncycastle.asn1.x509.CRLNumber;
import org.bouncycastle.asn1.x509.CRLReason;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.jcajce.JcaX509CRLConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v2CRLBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import plp.config.AppConfig;
import plp.config.ConfigKeys;
import plp.lib.ConfigPathResolver;
import plp.lib.DeviceCertStore;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.cert.X509CRL;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import java.util.Properties;

/**
 * The certificates of the blocked devices, for the MQTT broker (crlfile of Mosquitto): one list for each MQTT CA, all in
 * mqtt.crl.file (mqtt.properties). A list is valid as long as its CA, because Mosquitto refuses every device once it has expired.
 */
public final class RevocationList
{
  private static final DateTimeFormatter DATABASE  = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
  private static final String            TEMPORARY = ".tmp";

  private RevocationList() {}

  public static boolean isConfigured(Properties mqtt)
  {
    return !fileName(mqtt).isEmpty();
  }

  public static boolean isWritten(Properties mqtt)
  {
    return isConfigured(mqtt) && Files.exists(Path.of(fileName(mqtt)));
  }

  private static String fileName(Properties mqtt)
  {
    return mqtt.getProperty(ConfigKeys.MQTT_CRL_FILE, "").trim();
  }

  /** Does nothing without mqtt.crl.file. If a list cannot be created, the file stays as it is. */
  public static synchronized void write(Properties mqtt) throws Exception
  {
    if (!isConfigured(mqtt)) return;

    List<String> ports = CertificateFile.mqttPorts();
    if (ports.isEmpty()) throw new IOException("no MQTT CA in " + AppConfig.caDirectory());

    StringWriter content = new StringWriter();
    int          count   = 0;
    try (JcaPEMWriter pem = new JcaPEMWriter(content))
    {
      for (String port : ports)
      {
        List<DeviceCertStore.Revoked> revoked = DeviceCertStore.getInstance().revoked(port);
        CaKeyStore ca = CaKeyStore.loadForPort(AppConfig.caDirectory(), port);
        if (!ca.isPair()) throw new IOException("the private key does not belong to the CA of port " + port);
        pem.writeObject(create(ca, revoked));
        count += revoked.size();
      }
    }

    // Mosquitto must never read half a list
    Path file      = ConfigPathResolver.resolve(fileName(mqtt), RevocationList.class).toAbsolutePath();
    Path temporary = file.resolveSibling(file.getFileName() + TEMPORARY);
    Files.createDirectories(file.getParent());
    Files.writeString(temporary, content.toString());
    Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    Log.i("[RevocationList] Written: " + file + " (" + count + " certificates)");
  }

  private static X509CRL create(CaKeyStore ca, List<DeviceCertStore.Revoked> revoked) throws Exception
  {
    Instant now     = Instant.now();
    var     builder = new JcaX509v2CRLBuilder(ca.certificate(), Date.from(now));
    builder.setNextUpdate(ca.certificate().getNotAfter());
    builder.addExtension(Extension.authorityKeyIdentifier, false, new JcaX509ExtensionUtils().createAuthorityKeyIdentifier(ca.certificate()));
    builder.addExtension(Extension.cRLNumber, false, new CRLNumber(BigInteger.valueOf(now.getEpochSecond())));
    for (DeviceCertStore.Revoked r : revoked)
    {
      Date since = Date.from(LocalDateTime.parse(r.since(), DATABASE).atZone(ZoneId.systemDefault()).toInstant());
      builder.addCRLEntry(new BigInteger(r.serialHex(), 16), since, CRLReason.privilegeWithdrawn);
    }
    String algorithm = ca.privateKey().getAlgorithm().startsWith("EC") ? "SHA256withECDSA" : "SHA256withRSA";
    return new JcaX509CRLConverter().setProvider("BC").getCRL(builder.build(new JcaContentSignerBuilder(algorithm).build(ca.privateKey())));
  }
}

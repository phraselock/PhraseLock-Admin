package plp.crypto;

import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import plp.config.AppConfig;
import plp.config.ConfigKeys;
import plp.lib.ConfigPathResolver;
import plp.lib.SmartCardConfig;

import javax.security.auth.x500.X500Principal;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * The certificates of a file that plp-admin works with, for the page Certificates. No private keys are read.
 * certificates: the certificate itself, then those above it. error: why there are none, otherwise null.
 */
public record CertificateFile(Purpose purpose, List<X509Certificate> certificates, String error)
{
  public enum Purpose
  {
    MQTT     ("MQTT",      "Signs the certificates of phones and PCs"),
    API      ("API",       "Signs the client certificate for PC, Mac and browser"),
    SMARTCARD("SmartCard", "Signs the card certificates"),
    OWN      ("plp-admin", "For the MQTT broker");

    public final String label;
    public final String task;

    Purpose(String label, String task)
    {
      this.label = label;
      this.task  = task;
    }
  }

  private static final String CA_FILES = "ca.*.pem";

  /** The CAs in ca.directory (application.properties) and the one of the SmartCards (smartcard.properties). */
  public static List<CertificateFile> authorities()
  {
    List<CertificateFile> result = new ArrayList<>();
    Path directory = Path.of(AppConfig.caDirectory());
    try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, CA_FILES))
    {
      for (Path file : files)
        result.add(read(file.getFileName().toString().startsWith(CaKeyStore.MQTT_PREFIX) ? Purpose.MQTT : Purpose.API, file));
    }
    catch (Exception ignored) {}   // reported below, there is no MQTT CA then
    if (result.stream().noneMatch(f -> f.purpose == Purpose.MQTT))
      result.add(new CertificateFile(Purpose.MQTT, List.of(), "No " + CaKeyStore.MQTT_PREFIX + "<port>.pem in " + directory));
    result.sort(Comparator.comparing(CertificateFile::purpose));

    Properties smartCard = SmartCardConfig.load();
    result.add(read(Purpose.SMARTCARD, smartCardFiles(smartCard.getProperty(ConfigKeys.CA_CERT, ""), smartCard.getProperty(ConfigKeys.CA_CHAIN, ""))));
    return result;
  }

  /** The client certificate that plp-admin shows to the broker. */
  public static CertificateFile own(Properties mqtt)
  {
    return read(Purpose.OWN, Path.of(mqtt.getProperty(ConfigKeys.TLS_CLIENT_CERT, "").trim()));
  }

  private static Path[] smartCardFiles(String... names)
  {
    List<Path> files = new ArrayList<>();
    for (String name : names) if (!name.isBlank()) files.add(ConfigPathResolver.resolve(name.trim(), CertificateFile.class));
    return files.toArray(new Path[0]);
  }

  private static CertificateFile read(Purpose purpose, Path... files)
  {
    Set<X509Certificate> certificates = new LinkedHashSet<>();   // ca.chain may contain ca.cert again
    for (Path file : files)
    {
      if (!Files.isRegularFile(file)) return new CertificateFile(purpose, List.of(), "File not found: " + file);
      try (InputStream in = Files.newInputStream(file))
      {
        for (Certificate c : CertificateFactory.getInstance("X.509").generateCertificates(in)) certificates.add((X509Certificate) c);
      }
      catch (Exception e)
      {
        return new CertificateFile(purpose, List.of(), "Cannot be read: " + file);
      }
    }
    return certificates.isEmpty()
      ? new CertificateFile(purpose, List.of(), "No certificate configured")
      : new CertificateFile(purpose, List.copyOf(certificates), null);
  }

  /** Common name, the whole name if there is none. */
  public static String nameOf(X500Principal principal)
  {
    X500Name name = X500Name.getInstance(principal.getEncoded());
    RDN[] cn = name.getRDNs(BCStyle.CN);
    return cn.length > 0 ? cn[0].getFirst().getValue().toString() : name.toString();
  }

  /** Signed by itself, there is nothing above it. */
  public static boolean isRoot(X509Certificate certificate)
  {
    return certificate.getSubjectX500Principal().equals(certificate.getIssuerX500Principal());
  }
}

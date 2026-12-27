package plp.crypto;

import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import plp.config.AppConfig;
import plp.config.ConfigKeys;
import plp.lib.ConfigPathResolver;
import plp.lib.SmartCardConfig;
import plp.ui.Text;

import javax.security.auth.x500.X500Principal;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivateKey;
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
 * The certificates of a file that plp-admin works with, for the pages Certificate Authorities and Client Certificates.
 * certificates: the certificate itself, then those above it. error: why there are none, otherwise null.
 * file: the first file they are from, null if none is configured. signingKey, rootKey: the private keys, null if it is not
 * known where they are. renewCommand: command for the server that renews the intermediate or the certificate of plp-admin, null if there is none.
 */
public record CertificateFile(Purpose purpose, List<X509Certificate> certificates, String error, Path file,
                              KeyFile signingKey, KeyFile rootKey, String renewCommand)
{
  public enum Purpose
  {
    MQTT     (Text.MQTT,          Text.AUTHORITY_MQTT_TASK,  Text.AUTHORITY_MQTT_KEY),
    API      (Text.AUTHORITY_API, Text.AUTHORITY_API_TASK,   Text.AUTHORITY_API_KEY),
    SMARTCARD(Text.SMARTCARD,     Text.AUTHORITY_CARD_TASK,  Text.AUTHORITY_CARD_KEY),
    OWN      (Text.PLP_ADMIN,     Text.CERTIFICATE_OWN_TASK, null);

    public final Text label;
    public final Text task;
    /** What the private key is needed for, null for the certificate of plp-admin. */
    public final Text keyUse;

    Purpose(Text label, Text task, Text keyUse)
    {
      this.label  = label;
      this.task   = task;
      this.keyUse = keyUse;
    }
  }

  private static final String CA_FILES   = "ca.*.pem";
  private static final String ROOT_START = "root.";

  /** Script of PhraseLock-Bridge, in the directory above the one with the CA. */
  private static final String RENEW_SCRIPT = "make_intermediate.sh";

  /** Creates the certificate of plp-admin, in a directory with its name. */
  private static final String OWN_SCRIPT = "make_client.sh";
  private static final String OWN_END    = ".crt";

  /** The CAs in ca.directory (application.properties) and the one of the SmartCards (smartcard.properties). */
  public static List<CertificateFile> authorities()
  {
    List<CertificateFile> result = new ArrayList<>();
    Path directory = Path.of(AppConfig.caDirectory());
    try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, CA_FILES))
    {
      for (Path file : files)
        result.add(read(name(file).startsWith(CaKeyStore.MQTT_NAME) ? Purpose.MQTT : Purpose.API, file).withKeys());
    }
    catch (Exception ignored) {}   // reported below, there is no MQTT CA then
    if (result.stream().noneMatch(f -> f.purpose == Purpose.MQTT))
      result.add(failed(Purpose.MQTT, Text.CERTIFICATE_NO_FILE.of(CaKeyStore.INTERMEDIATE_START + CaKeyStore.MQTT_NAME + "<port>" + CaKeyStore.CERTIFICATE_END, directory)));
    result.sort(Comparator.comparing(CertificateFile::purpose));

    Properties smartCard = SmartCardConfig.load();
    CertificateFile card = read(Purpose.SMARTCARD, smartCardFiles(smartCard.getProperty(ConfigKeys.CA_CERT, ""), smartCard.getProperty(ConfigKeys.CA_CHAIN, "")));
    Path[] cardKey = smartCardFiles(smartCard.getProperty(ConfigKeys.CA_KEY, ""));
    result.add(card.error != null || cardKey.length == 0 ? card
      : new CertificateFile(card.purpose, card.certificates, null, card.file, new KeyFile(cardKey[0], null), null, null));
    return result;
  }

  /** The broker ports that have a CA, each once; ca.directory can still contain the older single CA of a port. */
  static List<String> mqttPorts()
  {
    return authorities().stream().filter(f -> f.purpose == Purpose.MQTT && f.error == null).map(CertificateFile::port).distinct().toList();
  }

  /** The CA with this id(), null if there is none that can be read. */
  public static CertificateFile find(String id)
  {
    return authorities().stream().filter(f -> f.error == null && f.id().equals(id)).findFirst().orElse(null);
  }

  /** Names a CA in the forms of the pages. */
  public String id()
  {
    return purpose + "-" + file.getFileName();
  }

  public boolean isKeyEntered()
  {
    return HandedKeys.of(certificates.get(0)) != null;
  }

  /** The key that was entered, otherwise the one from the file. null if there is none that belongs to the CA. */
  public PrivateKey key()
  {
    PrivateKey entered = HandedKeys.of(certificates.get(0));
    if (entered != null) return entered;
    if (signingKey == null || !signingKey.isReadable()) return null;
    try
    {
      PrivateKey key = CaKeyStore.readPrivateKey(signingKey.path().toString());
      return new CaKeyStore(certificates.get(0), key).isPair() ? key : null;
    }
    catch (IOException | RuntimeException e) { return null; }
  }

  /** The client certificate that plp-admin shows to the broker. */
  public static CertificateFile own(Properties mqtt)
  {
    CertificateFile own = read(Purpose.OWN, Path.of(mqtt.getProperty(ConfigKeys.TLS_CLIENT_CERT, "").trim()));
    return own.error != null ? own : new CertificateFile(own.purpose, own.certificates, null, own.file, null, null, ownRenewCommand(own.file));
  }

  /** null if the file is not from the script: <area>/mqtt_<port>/mqtt_<port>.crt, plp-admin has a link to it. */
  private static String ownRenewCommand(Path file)
  {
    try
    {
      Path   directory = file.toRealPath().getParent();
      Path   area      = directory.getParent();
      String name      = directory.getFileName().toString();
      if (!name.startsWith(CaKeyStore.MQTT_NAME) || !file.toRealPath().endsWith(name + OWN_END) || !Files.isRegularFile(area.resolve(OWN_SCRIPT))) return null;
      return "cd " + area + " && ./" + OWN_SCRIPT + " " + name.substring(CaKeyStore.MQTT_NAME.length());
    }
    catch (IOException e) { return null; }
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
      if (!Files.isRegularFile(file)) return failed(purpose, Text.CERTIFICATE_NOT_FOUND.of(file));
      try (InputStream in = Files.newInputStream(file))
      {
        for (Certificate c : CertificateFactory.getInstance("X.509").generateCertificates(in)) certificates.add((X509Certificate) c);
      }
      catch (Exception e)
      {
        return failed(purpose, Text.CERTIFICATE_UNREADABLE.of(file));
      }
    }
    return certificates.isEmpty()
      ? failed(purpose, Text.CERTIFICATE_NOT_SET.of())
      : new CertificateFile(purpose, List.copyOf(certificates), null, files[0], null, null, null);
  }

  private static CertificateFile failed(Purpose purpose, String error)
  {
    return new CertificateFile(purpose, List.of(), error, null, null, null, null);
  }

  /** The part of the file name that stands for the server or the port: ca.intermediate.<name>.pem or ca.<name>.pem */
  public String name()
  {
    return name(file);
  }

  /** Of an MQTT CA. */
  private String port()
  {
    return name().substring(CaKeyStore.MQTT_NAME.length());
  }

  private static String name(Path file)
  {
    String name = file.getFileName().toString();
    return name.substring(start(file).length(), name.length() - CaKeyStore.CERTIFICATE_END.length());
  }

  private static String start(Path file)
  {
    return file.getFileName().toString().startsWith(CaKeyStore.INTERMEDIATE_START) ? CaKeyStore.INTERMEDIATE_START : CaKeyStore.SINGLE_START;
  }

  /** ca.directory contains links, keys and script are where the CA really is. */
  private CertificateFile withKeys() throws IOException
  {
    if (error != null) return this;
    Path    directory    = file.toRealPath().getParent();
    String  signing      = start(file) + name() + CaKeyStore.KEY_END;
    KeyFile signingKey   = new KeyFile(directory.resolve(signing), file.resolveSibling(signing));
    boolean intermediate = certificates.size() > 1;
    return new CertificateFile(purpose, certificates, null, file, signingKey,
      intermediate ? new KeyFile(directory.resolve(ROOT_START + name() + CaKeyStore.KEY_END), null) : null,
      intermediate ? renewCommand(directory.getParent()) : null);
  }

  /** area: directory of PhraseLock-Bridge with the script, for example clients-mqtt */
  private String renewCommand(Path area)
  {
    if (area == null || !Files.isRegularFile(area.resolve(RENEW_SCRIPT))) return null;
    String port = purpose == Purpose.MQTT ? port() + " " : "";
    return "cd " + area + " && ./" + RENEW_SCRIPT + " " + port + "<root key file>";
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

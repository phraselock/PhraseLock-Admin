package plp.service;

import com.ipoxo.plcore.lib.Log;
import plp.config.AppConfig;
import plp.crypto.RevocationList;
import plp.handler.MqttService;
import plp.lib.AdminSessionDao;
import plp.lib.ConfigPathResolver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * State of the installation for the page Setup.
 * licence: a valid licence token. adminKey: an administrator can sign in with a FIDO key. broker: connected to the MQTT broker.
 * revocationList: plp-admin has written the list for the broker.
 */
public record Setup(boolean licence, boolean adminKey, boolean broker, boolean revocationList)
{
  /** Written by install.sh. */
  private static final String SUMMARY_FILE = "admin-setup.txt";

  /** The admin token as install.sh creates it; the page does not show it. */
  private static final String TOKEN_PATTERN = "\\b[0-9a-f]{64}\\b";
  private static final String TOKEN_HIDDEN  = "********";

  /** Set in plp-admin.service: systemd starts plp-admin again after an exit with an error code. */
  private static final String RESTART_VARIABLE = "PLP_ADMIN_RESTART";
  private static final int    EXIT_RESTART     = 3;
  private static final long   RESTART_DELAY_MS = 500;   // the browser gets its answer before

  public static Setup current()
  {
    return new Setup(CoreLicence.current() != null, AdminSessionDao.hasAdminKey(), MqttService.getInstance().isConnected(), hasRevocationList());
  }

  /** Number of steps that are not done yet. */
  public int open()
  {
    int open = 0;
    for (boolean done : new boolean[] {licence, adminKey, broker, revocationList}) if (!done) open++;
    return open;
  }

  private static boolean hasRevocationList()
  {
    try { return RevocationList.isWritten(MqttService.loadConfig()); }
    catch (Exception e) { return false; }
  }

  /** What install.sh has written about the installation, without the admin token. Null if there is no file or it cannot be read. */
  public static String summary()
  {
    Path file = ConfigPathResolver.resolve(SUMMARY_FILE, Setup.class);
    if (!Files.isReadable(file)) return null;
    try { return Files.readString(file).replaceAll(TOKEN_PATTERN, TOKEN_HIDDEN); }
    catch (IOException e)
    {
      Log.e("[Setup] " + e);
      return null;
    }
  }

  /** The .p12 that was created during the installation. Null if none is configured or it cannot be read. */
  public static Path p12()
  {
    String file = AppConfig.p12File();
    if (file.isEmpty()) return null;
    Path path = Path.of(file);
    return Files.isRegularFile(path) && Files.isReadable(path) ? path : null;
  }

  // ── Restart ───────────────────────────────────────────────────────────────

  /** Without systemd nobody would start plp-admin again. */
  public static boolean canRestart()
  {
    return Boolean.parseBoolean(System.getenv(RESTART_VARIABLE));
  }

  /** Ends plp-admin in a moment, systemd starts it again. */
  public static void restart()
  {
    if (!canRestart()) return;
    Log.i("[Setup] Restart requested in the admin UI");
    Thread.ofPlatform().name("restart").start(() ->
    {
      try { Thread.sleep(RESTART_DELAY_MS); }
      catch (InterruptedException ignored) {}
      Runtime.getRuntime().halt(EXIT_RESTART);   // at once, like KillSignal=SIGKILL in plp-admin.service
    });
  }
}

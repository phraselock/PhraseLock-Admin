package plp.lib;

import com.ipoxo.plcore.lib.Log;
import plp.config.ConfigKeys;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Properties;

/**
 * Restarts Mosquitto. plp-admin has no right to do that itself: it creates the file mosquitto.restart.file (mqtt.properties),
 * systemd (plp-mosquitto-restart.path) sees it and runs a script as root, which restarts Mosquitto and then deletes the file.
 */
public class BrokerRestart
{
  private static final Duration SCRIPT_TIMEOUT     = Duration.ofSeconds(20);
  private static final int      POLL_MS            = 200;
  private static final int      CONNECT_TIMEOUT_MS = 3000;

  /** Without the file name the page shows only the command. */
  public static boolean isConfigured(Properties mqtt)
  {
    return !fileName(mqtt).isEmpty();
  }

  private static String fileName(Properties mqtt)
  {
    return mqtt.getProperty(ConfigKeys.BROKER_RESTART_FILE, "").trim();
  }

  /** Waits for the end of the restart. Returns true if the broker accepts connections afterwards. */
  public static synchronized boolean run(Properties mqtt)
  {
    if (!isConfigured(mqtt)) return false;
    Path request = Path.of(fileName(mqtt));
    try
    {
      Files.writeString(request, "");
      Instant end = Instant.now().plus(SCRIPT_TIMEOUT);
      while (Files.exists(request) && Instant.now().isBefore(end)) Thread.sleep(POLL_MS);
      if (Files.deleteIfExists(request)) throw new IOException("no answer to " + request + ", is plp-mosquitto-restart.path active?");
      connect(mqtt.getProperty(ConfigKeys.BROKER_URL, ""));
      Log.i("[BrokerRestart] Mosquitto restarted");
      return true;
    }
    catch (InterruptedException e)
    {
      Thread.currentThread().interrupt();
      return false;
    }
    catch (Exception e)
    {
      Log.e("[BrokerRestart] Mosquitto not restarted: " + e.getMessage());
      return false;
    }
  }

  private static void connect(String brokerUrl) throws IOException
  {
    URI broker = URI.create(brokerUrl.trim());
    try (Socket socket = new Socket())
    {
      socket.connect(new InetSocketAddress(broker.getHost(), broker.getPort()), CONNECT_TIMEOUT_MS);
    }
  }
}

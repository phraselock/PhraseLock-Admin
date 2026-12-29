package plp.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Version of plp-admin. The build writes it from build.gradle into version.properties. */
public final class AppVersion
{
  private static final String FILE = "/version.properties";
  private static final String KEY  = "version";

  /** For example "plp-admin 1.2.3". */
  public static final String NAME_AND_VERSION = "plp-admin " + load();

  private AppVersion() {}

  private static String load()
  {
    Properties properties = new Properties();
    try (InputStream in = AppVersion.class.getResourceAsStream(FILE))
    {
      if (in != null) properties.load(in);
    }
    catch (IOException e)
    {
      throw new RuntimeException("Failed to load " + FILE, e);
    }
    return properties.getProperty(KEY, "");
  }
}

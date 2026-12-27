package plp.crypto;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/** Where the private key of a CA is, or was after the installation. link: a link of plp-admin to it, null if there is none. */
public record KeyFile(Path path, Path link)
{
  /** Works without the right to read the file. */
  public boolean isOnServer()
  {
    return Files.exists(path);
  }

  public boolean isReadable()
  {
    return Files.isReadable(path);
  }

  public String deleteCommand()
  {
    boolean linked = link != null && !link.equals(path) && Files.exists(link, LinkOption.NOFOLLOW_LINKS);
    return "rm " + path + (linked ? " " + link : "");
  }
}

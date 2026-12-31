package plp.processor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Permissions of the KeePass file when it is replaced. */
class BESKeePassTest
{
  private static final String PRIVATE = "rw-------";
  private static final String SHARED  = "rw-rw-r--";

  @TempDir
  private Path directory;

  private Path file(String name, String permissions) throws Exception
  {
    Path file = Files.writeString(directory.resolve(name), name);
    return Files.setPosixFilePermissions(file, PosixFilePermissions.fromString(permissions));
  }

  private static String permissions(Path file) throws Exception
  {
    return PosixFilePermissions.toString(Files.getPosixFilePermissions(file));
  }

  @Test
  void permissionsAreKept() throws Exception
  {
    Path newFile = file("new", SHARED);
    BESKeePass.keepPermissions(file("old", PRIVATE), newFile);
    assertEquals(PRIVATE, permissions(newFile));
    BESKeePass.keepPermissions(file("old", SHARED), newFile);
    assertEquals(SHARED, permissions(newFile));
  }

  @Test
  void withoutAnOldFileNothingChanges() throws Exception
  {
    Path newFile = file("new", SHARED);
    BESKeePass.keepPermissions(directory.resolve("missing"), newFile);
    assertEquals(SHARED, permissions(newFile));
  }
}

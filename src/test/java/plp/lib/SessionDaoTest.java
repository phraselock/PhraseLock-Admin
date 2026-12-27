package plp.lib;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SessionDaoTest
{
  @Test
  void sessionEndsWithLogoutAndTime()
  {
    String session = SessionDao.create("anna");
    String other   = SessionDao.create("bert");
    assertEquals("anna", SessionDao.findUserId(session));
    SessionDao.delete(session);
    assertNull(SessionDao.findUserId(session));
    assertEquals("bert", SessionDao.findUserId(other));
    assertNull(SessionDao.findUserId(SessionDao.create("anna", 0)), "expired");
    assertNull(SessionDao.findUserId(null));
  }

  @Test
  void allSessionsOfAPersonEnd()
  {
    String first  = SessionDao.create("carl");
    String second = SessionDao.create("carl");
    String other  = SessionDao.create("dora");
    SessionDao.deleteByUserId("carl");
    assertNull(SessionDao.findUserId(first));
    assertNull(SessionDao.findUserId(second));
    assertEquals("dora", SessionDao.findUserId(other));
  }
}

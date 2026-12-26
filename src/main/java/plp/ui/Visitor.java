package plp.ui;

import plp.config.Paths;
import plp.lib.UserStore;

/**
 * Who has opened the page, see LoginHandler.visitor.
 * user: administrator signed in with a FIDO key, otherwise null. token: signed in with admin.token.
 * origin: address of the server as in the browser, for example https://admin.company.com.
 */
public record Visitor(UserStore.User user, boolean token, String origin)
{
  /** Address to pass on to the users. */
  public String registerUrl()
  {
    return origin + Paths.WEBAUTHN_REGISTER_PAGE;
  }
}

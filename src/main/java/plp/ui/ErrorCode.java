package plp.ui;

import plp.lib.KeyProtection;

/** Result of an action that a page shows: the code in the address (parameter error) and its text. */
public enum ErrorCode
{
  NAME_MISSING("name-missing", Text.ERROR_NAME_MISSING),
  EMAIL_MISSING("email-missing", Text.ERROR_EMAIL_MISSING),
  EMAIL_ARCHIVED("email-archived", Text.ERROR_EMAIL_ARCHIVED),
  EMAIL_TAKEN("email-taken", Text.ERROR_EMAIL_TAKEN),
  USERNAME_MISSING("username-missing", Text.ERROR_USERNAME_MISSING),
  USERNAME_TAKEN("username-taken", Text.ERROR_USERNAME_TAKEN),
  USERNAME_FIXED("username-fixed", Text.ERROR_USERNAME_FIXED),
  USER_EXISTS("user-exists", Text.ERROR_USER_EXISTS),
  HAS_CERTS("has-certs", Text.ERROR_HAS_CERTS),
  KEY_UNREADABLE("key-unreadable", Text.ERROR_KEY_UNREADABLE),
  KEY_WRONG("key-wrong", Text.ERROR_KEY_WRONG),
  PASSWORD_WRONG("password-wrong", Text.ERROR_PASSWORD_WRONG),
  PASSWORD_SHORT("password-short", Text.ERROR_PASSWORD_SHORT, KeyProtection.MIN_PASSWORD_LENGTH),
  PASSWORDS_DIFFER("passwords-differ", Text.ERROR_PASSWORDS_DIFFER),
  KEYS_LOCKED("keys-locked", Text.ERROR_KEYS_LOCKED),
  KEYS_REMAIN("keys-remain", Text.ERROR_KEYS_REMAIN),
  P12_FAILED("p12", Text.ERROR_P12_FAILED),
  CERT_FAILED("cert", Text.ERROR_CERT_FAILED),
  CRL_FAILED("crl", Text.ERROR_CRL_FAILED),
  DEVICE_CRL_FAILED("device-crl", Text.ERROR_DEVICE_CRL_FAILED),
  ASSIGNED("assigned", Text.ERROR_ASSIGNED),
  /** UserPage shows the entries that are in the way instead of this text. */
  IN_USE("in-use", Text.ERROR_FAILED),
  FAILED("save", Text.ERROR_FAILED);

  public final String code;

  private final Text     text;
  private final Object[] arguments;

  ErrorCode(String code, Text text, Object... arguments)
  {
    this.code      = code;
    this.text      = text;
    this.arguments = arguments;
  }

  public String message()
  {
    return text.of(arguments);
  }

  /** null without a code, FAILED for an unknown one. */
  public static ErrorCode of(String code)
  {
    if (code == null) return null;
    for (ErrorCode e : values()) if (e.code.equals(code)) return e;
    return FAILED;
  }
}

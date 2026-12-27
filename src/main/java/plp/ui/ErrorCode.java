package plp.ui;

import plp.lib.KeyProtection;

/** Result of an action that a page shows: the code in the address (parameter error) and its text. */
public enum ErrorCode
{
  NAME_MISSING("name-missing",
    "Not saved: a name is required."),
  EMAIL_MISSING("email-missing",
    "Not saved: an email is required."),
  EMAIL_ARCHIVED("email-archived",
    "Not saved: an archived user has this email. Restore this user on the page Users (Show archived)."),
  EMAIL_TAKEN("email-taken",
    "Not saved: this email is already used by another entry (it may belong to an archived user)."),
  USERNAME_MISSING("username-missing",
    "Not saved: a username is required."),
  USERNAME_TAKEN("username-taken",
    "Not saved: this username is already used by another SmartCard (it may belong to an archived user)."),
  USERNAME_FIXED("username-fixed",
    "Not saved: there are certificates for the current username."),
  USER_EXISTS("user-exists",
    "No user created: there is already a user with this email. Assign the entry on the page Users."),
  HAS_CERTS("has-certs",
    "Not deleted: there are certificates for this SmartCard. Revoke and delete them first, or archive the user to hide " +
    "the SmartCard. A deleted certificate also leaves the CRL and is accepted again until it expires."),
  KEY_UNREADABLE("key-unreadable",
    "Not taken: this is not a private key in PEM format, or its password is wrong."),
  KEY_WRONG("key-wrong",
    "Not taken: this key does not belong to this CA."),
  PASSWORD_WRONG("password-wrong",
    "The password is wrong."),
  PASSWORD_SHORT("password-short",
    "Not saved: the password needs at least " + KeyProtection.MIN_PASSWORD_LENGTH + " characters."),
  PASSWORDS_DIFFER("passwords-differ",
    "Not saved: the two entries of the new password are not the same."),
  KEYS_LOCKED("keys-locked",
    "The private keys of the SmartCards are locked. Enter the password on the page SmartCards, SmartCard Key Encryption."),
  KEYS_REMAIN("keys-remain",
    "Saved, but the database file may still contain the previous private keys. The cause is in the log of plp-admin. " +
    "Set the password once more to repeat the clean-up."),
  P12_FAILED("p12",
    "No .p12 created. Name and password are required; for other causes see the log of plp-admin."),
  CERT_FAILED("cert",
    "No certificate issued. The private key of the SmartCard CA may be missing, see the page Certificate Authorities."),
  CRL_FAILED("crl",
    "Saved, but the revocation list was not written: Windows does not know the change yet. The private key of the SmartCard " +
    "CA may be missing, see the page Certificate Authorities. The list is written as soon as the key is entered."),
  ASSIGNED("assigned",
    "Not assigned: the entry already belongs to another user."),
  /** UserPage shows the entries that are in the way instead of this text. */
  IN_USE("in-use",
    "Not saved. See the log of plp-admin."),
  FAILED("save",
    "Not saved. See the log of plp-admin.");

  public final String code;
  public final String message;

  ErrorCode(String code, String message)
  {
    this.code    = code;
    this.message = message;
  }

  /** null without a code, FAILED for an unknown one. */
  public static ErrorCode of(String code)
  {
    if (code == null) return null;
    for (ErrorCode e : values()) if (e.code.equals(code)) return e;
    return FAILED;
  }
}

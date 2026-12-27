package plp.lib;

/** Kind of a device that requests a certificate; value: field "os" of the request. */
public enum DeviceOs
{
  WINDOWS("win",     "Windows", false),
  LINUX  ("linux",   "Linux",   false),
  MAC    ("apple",   "Mac",     false),
  IOS    ("ios",     "iOS",     true),
  ANDROID("android", "Android", true);

  public final String  value;
  public final String  label;
  public final boolean phone;

  DeviceOs(String value, String label, boolean phone)
  {
    this.value = value;
    this.label = label;
    this.phone = phone;
  }

  /** Null if the value is unknown. */
  public static DeviceOs of(String value)
  {
    for (DeviceOs os : values()) if (os.value.equals(value)) return os;
    return null;
  }
}

package plp.lib;

import java.util.List;

/** Result of a search in a list: the first entries, and how many match in total. */
public record Found<T>(List<T> entries, int total)
{
  /** Entries a list shows at most; the others are reached with the search. */
  public static final int LIST_LIMIT   = 100;
  /** Entries a selection box offers at most. */
  public static final int SELECT_LIMIT = 20;

  public static <T> Found<T> none()
  {
    return new Found<>(List.of(), 0);
  }
}

package dev.plugdesk.desk;

import dev.crystal.plugins.api.RoleInterface;

import java.util.List;
import java.util.Map;

/**
 * A catalogue outside the application that tells more about something offered, by the name it knows it by
 * ({@link Action#known()}): when and who made the real one, pictures of it, and where to read more.
 */
@RoleInterface
public interface KnowsAbout {

  /** What it knows of that, or null when that is not its to know. Asked away from the window's thread: it may go far. */
  About about(String known);

  /**
   * @param then     when, who and for how much, in a line
   * @param said     what the catalogue says of it in a line, or null
   * @param more     what else it says, at length, or null
   * @param pictures where pictures of the real one are, the best first
   * @param facts    more, each under its name, in order
   * @param links    where to read more, each under what it is, in order
   */
  record About(String then, String said, String more, List<String> pictures, Map<String, String> facts,
               Map<String, String> links) {
  }
}

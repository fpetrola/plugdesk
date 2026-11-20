package dev.plugdesk.desk;

import dev.crystal.plugins.api.RoleInterface;

import java.awt.Image;
import java.util.Map;

/**
 * A catalogue outside the application that tells more about something offered, by the name it knows it by
 * ({@link Action#known()}): when and who made the real one, a picture of it, and where to read more.
 */
@RoleInterface
public interface KnowsAbout {

  /** What it knows of that, or null when that is not its to know. Asked away from the window's thread: it may go far. */
  About about(String known);

  /**
   * @param then    when, who and for how much, in a line
   * @param said    what the catalogue says of it, or null
   * @param picture the real one, or null
   * @param facts   more, each under its name, in order
   * @param link    where to read the rest, or null
   * @param where   the name of the catalogue, for the link
   */
  record About(String then, String said, Image picture, Map<String, String> facts, String link, String where) {
  }
}

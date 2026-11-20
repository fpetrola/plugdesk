package dev.plugdesk.desk;

import dev.plugdesk.app.Configuration;
import dev.plugdesk.app.Section;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the desk keeps of itself from one run to the next: where its window was, the look it wore, how its layout
 * was arranged (where the dividers were, in a docked one), and what was chosen last.
 */
@Section("desk")
public class DeskConfiguration {
  public String look;
  public int x = -1;
  public int y = -1;
  public int width;
  public int height;
  public Map<String, String> arrangement = new TreeMap<>();
  /** The paths of what was chosen, the last first. */
  public List<String> chosen = new ArrayList<>();
  private static final int REMEMBERED = 20;

  public static DeskConfiguration kept() {
    return Configuration.shared().of(DeskConfiguration.class);
  }

  /** Where the window was, or null the first time. */
  public Rectangle place() {
    return width > 0 && height > 0 ? new Rectangle(x, y, width, height) : null;
  }

  /** Keeps how that layout is arranged now. */
  public void keep(Layout layout) {
    arrangement = new TreeMap<>(layout.arrangement());
  }

  /** That layout arranged as it was kept; as it comes, the first time. */
  public void arrange(Layout layout) {
    if (!arrangement.isEmpty()) layout.arrange(arrangement);
  }

  public void place(Rectangle place) {
    x = place.x;
    y = place.y;
    width = place.width;
    height = place.height;
  }

  /**
   * Keeps what was chosen from inside a submenu, which is what takes finding again. What is on a menu itself is seen at
   * a glance, and the last thing chosen there is mostly Quit.
   */
  public void chose(Action action) {
    if (action.path().split("/").length < 3) return;
    chosen.remove(action.path());
    chosen.addFirst(action.path());
    if (chosen.size() > REMEMBERED) chosen.removeLast();
  }

  /** Those chosen lately, the last first; then the rest, as they came. */
  public List<Action> lately(List<Action> offered) {
    return offered.stream().sorted(Comparator.comparingInt(this::howLongAgo)).toList();
  }

  public boolean wasChosen(Action action) {
    return chosen.contains(action.path());
  }

  private int howLongAgo(Action action) {
    int at = chosen.indexOf(action.path());
    return at < 0 ? Integer.MAX_VALUE : at;
  }
}

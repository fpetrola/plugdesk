package dev.plugdesk.standard.suggestions;

import dev.plugdesk.desk.Action;
import dev.plugdesk.desk.DeskConfiguration;
import dev.plugdesk.desk.KnowsAbout;
import dev.plugdesk.desk.Shelves;
import dev.plugdesk.desk.Window;
import dev.plugdesk.desk.Workbench;

import javax.swing.JComponent;
import java.awt.Image;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Everything on the desk that says what it is, on shelves: the menu each is in. Each card has a picture, what it opens
 * drawn as it opens, and a line of what it is; choosing it does it, bringing its plugin first when it is not here.
 * Above the shelves, what was chosen lately.
 */
final class Catalogue implements Shelves.Of<Action> {

  static final String YOURS = "Yours";
  static final String SUGGESTED = "Suggested";
  static final String EVERYTHING = "Everything";

  private final Workbench desk;
  private List<Action> all;
  private Map<String, List<Action>> onShelves;

  /** The window it is, under that path. */
  static Window opening(Workbench desk, String path) {
    return new Window() {
      public String path() {
        return path;
      }

      public JComponent open() {
        return shelves(desk);
      }
    };
  }

  static Shelves<Action> shelves(Workbench desk) {
    Catalogue catalogue = new Catalogue(desk);
    return new Shelves<>(catalogue, catalogue.on(YOURS, "").get().isEmpty() ? EVERYTHING : YOURS,
        (name, looked) -> desk.arrangement().show(name, looked, Window.Side.FREE));
  }

  Catalogue(Workbench desk) {
    this.desk = desk;
    takeStock();
  }

  /** What there is now: a plugin brought or taken out changes what a card can do. */
  private void takeStock() {
    List<Action> offered = desk.offered();
    this.all = java.util.stream.Stream.concat(offered.stream(), dev.plugdesk.desk.Offered.told(offered).stream())
        .filter(action -> action.description() != null)
        .collect(Collectors.toMap(Action::text, action -> action, (first, again) -> first.opens() ? first : again, LinkedHashMap::new))
        // By shelf and name, not by where each goes in the menus: bringing one would move it, from under the pointer.
        .values().stream().sorted(java.util.Comparator.comparing(Action::shelf)
            .thenComparing(Action::text, String.CASE_INSENSITIVE_ORDER)).toList();
    this.onShelves = all.stream().collect(Collectors.groupingBy(Action::shelf, TreeMap::new, Collectors.toList()));
  }

  /** What the application suggests to begin with, by name, in its order: {@code suggested} in what it says it is. */
  private List<Action> suggested() {
    String said = dev.plugdesk.app.Application.it().said("suggested");
    return said == null ? List.of() : java.util.Arrays.stream(said.split(",")).map(String::trim)
        .flatMap(name -> all.stream().filter(action -> action.text().equals(name)).limit(1)).toList();
  }

  public String title() {
    return "Catalogue";
  }

  public String subtitle() {
    return "Everything that goes on the desk: " + all.size() + " things on " + onShelves.size() + " shelves";
  }

  public String finding() {
    return "Find by name, by what it does or by its shelf";
  }

  public List<Shelves.Shelf> shelves() {
    List<Shelves.Shelf> shelves = new ArrayList<>();
    shelves.add(new Shelves.Shelf(null, YOURS, on(YOURS, "").get().size()));
    shelves.add(new Shelves.Shelf(null, SUGGESTED, suggested().size()));
    onShelves.forEach((name, things) -> shelves.add(new Shelves.Shelf(shelves.size() == 2 ? "Shelves" : null, name, things.size())));
    shelves.add(new Shelves.Shelf(null, EVERYTHING, all.size()));
    return shelves;
  }

  public Supplier<List<Action>> on(String shelf, String words) {
    String asked = words.toLowerCase();
    if (!asked.isEmpty())
      return () -> all.stream().filter(action -> (Palette.said(action) + " " + action.shelf()).toLowerCase().contains(asked)).toList();
    if (SUGGESTED.equals(shelf)) return this::suggested;
    if (YOURS.equals(shelf))
      return () -> DeskConfiguration.kept().lately(all).stream().takeWhile(DeskConfiguration.kept()::wasChosen).toList();
    return () -> EVERYTHING.equals(shelf) || shelf == null ? all : onShelves.getOrDefault(shelf, List.of());
  }

  public String hint(String shelf, String words, int found) {
    return !words.isEmpty() ? found + " that say “" + words + "”"
        : YOURS.equals(shelf) ? "What you opened last, the last first"
        : SUGGESTED.equals(shelf) ? "Where to begin: what most people use first"
        : found + (found == 1 ? " thing" : " things") + ". Choose one to see it; twice to open it.";
  }

  public String nothing(String shelf, String words) {
    return YOURS.equals(shelf) && words.isEmpty() ? "Nothing here yet: what you open, here or from the menus, is kept here."
        : "Nothing says that.";
  }

  public Shelves.Card card(Action action) {
    List<String> chips = new ArrayList<>();
    if (action.needs() != null) chips.add("Not here yet");
    if (DeskConfiguration.kept().wasChosen(action)) chips.add("Used lately");
    if (action.broughtBy() != null && dev.plugdesk.app.Plugins.leaving(action.broughtBy())) chips.add("Leaves on the next start");
    return new Shelves.Card(action.text(), action.description(), action.shelf(), chips);
  }

  /**
   * Its pictures: the real one's, as its jar or the catalogues outside have them, then what it opens; its drawing only
   * when it has none. One from far away shows what is here until it arrives.
   */
  public List<Shelves.Picture> pictures(Action action, KnowsAbout.About about) {
    Shelves.Picture symbol = symbol(action);
    Shelves.Picture window = action.picture() != null ? Shelves.Picture.at(action.picture()).ofAWindow().or(symbol) : null;
    Shelves.Picture first = window != null ? window : symbol;
    List<Shelves.Picture> pictures = new ArrayList<>();
    List<String> real = action.picturesOfTheRealOne();
    (real.isEmpty() && about != null ? about.pictures() : real).forEach(at -> pictures.add(Shelves.Picture.at(at).or(first)));
    if (pictures.isEmpty() || window != null) pictures.add(first);
    return pictures;
  }

  /** What stands for it when nothing shows it: its drawing, large and in the look's ink, or a piece of a puzzle. */
  private static Shelves.Picture symbol(Action action) {
    String named = action.symbol() == null ? "puzzle" : action.symbol();
    java.net.URL svg = dev.plugdesk.desk.Widgets.class.getResource("/icons/tabler/" + named + ".svg");
    java.net.URL drawn = svg == null ? dev.plugdesk.desk.Widgets.class.getResource("/icons/tabler/puzzle.svg") : svg;
    return Shelves.Picture.drawn("symbol:" + named, () -> {
      // Small in the middle of a card's shape, in the look's quieter ink: a sign of what it is, not a picture of it.
      java.awt.Color ink = javax.swing.UIManager.getColor("Label.disabledForeground");
      java.awt.Image icon = dev.plugdesk.desk.Widgets.icon(drawn, 88,
          ink != null ? ink : javax.swing.UIManager.getColor("Label.foreground")).getImage();
      java.awt.image.BufferedImage card = new java.awt.image.BufferedImage(300, 220, java.awt.image.BufferedImage.TYPE_INT_ARGB);
      java.awt.Graphics2D pen = card.createGraphics();
      pen.drawImage(icon, (300 - 88) / 2, (220 - 88) / 2, null);
      pen.dispose();
      return card;
    });
  }

  public Shelves.Detail detail(Action action, KnowsAbout.About about) {
    Map<String, String> facts = new LinkedHashMap<>();
    facts.put("Shelf", action.shelf());
    if (action.opens()) facts.put("In the menus", action.path().replace("/", "  ›  ").replace('∕', '/'));
    String brought = action.broughtBy();
    if (action.needs() != null || brought != null) facts.put("Comes in", action.needs() != null ? action.needs() : brought);
    List<Shelves.Doing> doings = new ArrayList<>();
    if (action.opens() || action.needs() != null)
      doings.add(new Shelves.Doing(action.needs() == null ? "Open" : action.opens() ? "Bring it and open" : "Bring it", () -> open(action)));
    boolean leaving = brought != null && dev.plugdesk.app.Plugins.leaving(brought);
    if (brought != null && !leaving) doings.add(new Shelves.Doing("Uninstall", () -> takeOut(brought)));
    return new Shelves.Detail(about == null ? action.shelf() : about.then(), action.description(), doings,
        leaving ? "Taken out: it was in use, so it is gone the next time this starts."
            : DeskConfiguration.kept().wasChosen(action) ? "You opened it lately: it is on Yours." : null, facts);
  }

  public String known(Action action) {
    return action.known();
  }

  public Object carried(Action action) {
    return action;
  }

  public void open(Action action) {
    desk.choose(action);
  }

  /** Shown again whenever what the desk offers changes, for as long as it is on the screen. */
  public void shownIn(Shelves<Action> shelves) {
    Runnable stop = desk.whenChanged(() -> {
      takeStock();
      shelves.again();
    });
    shelves.addHierarchyListener(change -> {
      if ((change.getChangeFlags() & java.awt.event.HierarchyEvent.DISPLAYABILITY_CHANGED) != 0 && !shelves.isDisplayable()) stop.run();
    });
  }

  /** Its plugin taken out, away from the window, and the desk told once it is. */
  private void takeOut(String plugin) {
    new javax.swing.SwingWorker<String, Void>() {
      protected String doInBackground() {
        List<String> later = dev.plugdesk.app.Plugins.remove(plugin);
        return later.isEmpty() ? null : String.join(", ", later) + " in use: taken out on the next start";
      }

      protected void done() {
        desk.changed();
        try {
          if (get() != null) dev.plugdesk.app.TellsThePerson.that(get());
        } catch (Exception couldNot) {
          dev.plugdesk.app.TellsThePerson.that(plugin + " could not be taken out: " + couldNot.getMessage());
        }
      }
    }.execute();
  }

}

package dev.plugdesk.standard.suggestions;

import dev.plugdesk.desk.Action;
import dev.plugdesk.desk.DeskConfiguration;
import dev.plugdesk.desk.KnowsAbout;
import dev.plugdesk.desk.Shelves;
import dev.plugdesk.desk.Window;
import dev.plugdesk.desk.Workbench;

import javax.swing.JComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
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
  static final String EVERYTHING = "Everything";

  private final Workbench desk;
  private final List<Action> all;
  private final Map<String, List<Action>> onShelves;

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
    this.all = desk.offered().stream().filter(action -> action.description() != null || action.preview() != null)
        .collect(Collectors.toMap(Action::text, action -> action, (first, again) -> first, LinkedHashMap::new))
        .values().stream().toList();
    this.onShelves = all.stream().collect(Collectors.groupingBy(Catalogue::shelfOf, TreeMap::new, Collectors.toList()));
  }

  /** The menu it is in, by its last name: the shelf. */
  static String shelfOf(Action action) {
    String menu = action.path().substring(0, action.path().lastIndexOf('/'));
    return menu.substring(menu.lastIndexOf('/') + 1);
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
    onShelves.forEach((name, things) -> shelves.add(new Shelves.Shelf(shelves.size() == 1 ? "Shelves" : null, name, things.size())));
    shelves.add(new Shelves.Shelf(null, EVERYTHING, all.size()));
    return shelves;
  }

  public Supplier<List<Action>> on(String shelf, String words) {
    String asked = words.toLowerCase();
    if (!asked.isEmpty())
      return () -> all.stream().filter(action -> (Palette.said(action) + " " + shelfOf(action)).toLowerCase().contains(asked)).toList();
    if (YOURS.equals(shelf))
      return () -> DeskConfiguration.kept().lately(all).stream().takeWhile(DeskConfiguration.kept()::wasChosen).toList();
    return () -> EVERYTHING.equals(shelf) || shelf == null ? all : onShelves.getOrDefault(shelf, List.of());
  }

  public String hint(String shelf, String words, int found) {
    return !words.isEmpty() ? found + " that say “" + words + "”"
        : YOURS.equals(shelf) ? "What you opened last, the last first"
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
    return new Shelves.Card(action.text(), action.description(), shelfOf(action), chips);
  }

  /** Its pictures: the real one's, as the catalogues outside have them, then what it opens. */
  public List<Shelves.Picture> pictures(Action action, KnowsAbout.About about) {
    List<Shelves.Picture> pictures = new ArrayList<>();
    if (about != null) about.pictures().forEach(at -> pictures.add(Shelves.Picture.at(at)));
    pictures.add(Shelves.Picture.drawn("drawn:" + action.path(), () -> draw(action)));
    return pictures;
  }

  public Shelves.Detail detail(Action action, KnowsAbout.About about) {
    Map<String, String> facts = new LinkedHashMap<>();
    facts.put("Shelf", shelfOf(action));
    facts.put("In the menus", action.path().replace("/", "  ›  ").replace('∕', '/'));
    if (action.needs() != null) facts.put("Comes in", action.needs());
    return new Shelves.Detail(about == null ? shelfOf(action) : about.then(), action.description(),
        List.of(new Shelves.Doing(action.needs() == null ? "Open" : "Bring it and open", () -> open(action))),
        DeskConfiguration.kept().wasChosen(action) ? "You opened it lately: it is on Yours." : null, facts);
  }

  public String known(Action action) {
    return action.known();
  }

  public void open(Action action) {
    desk.choose(action);
  }

  /** What it opens, laid out and painted where nobody sees it; null when it has nothing to show or cannot be made. */
  private static Image draw(Action action) {
    try {
      JComponent window = action.preview();
      if (window == null) return null;
      Dimension size = window.getSize().width > 0 ? window.getSize() : window.getPreferredSize();
      window.setSize(size);
      layOut(window);
      BufferedImage image = new BufferedImage(Math.max(1, size.width), Math.max(1, size.height), BufferedImage.TYPE_INT_ARGB);
      Graphics2D pen = image.createGraphics();
      window.paint(pen);
      pen.dispose();
      return image;
    } catch (RuntimeException cannotBeMadeHere) {
      return null;
    }
  }

  private static void layOut(Component component) {
    component.doLayout();
    if (component instanceof Container inside) for (Component part : inside.getComponents()) layOut(part);
  }
}

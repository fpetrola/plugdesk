package dev.plugdesk.desk;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.datatransfer.Transferable;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Things on shelves, the way a catalogue shows them: the shelves down the left, the things on the one chosen as cards in
 * the middle, and the one picked told at length on the right, with its pictures, what can be done with it, its facts,
 * and what the catalogues outside know of it ({@link KnowsAbout}). What the things are, and where they come from, is
 * said by an {@link Of}. Its colours are the look's.
 */
public final class Shelves<T> extends JPanel {

  /** What is on the shelves, and what each thing says of itself. */
  public interface Of<T> {
    String title();

    String subtitle();

    /** What the search field finds by. */
    String finding();

    /** The shelves, in order, each under its heading when it begins a group. */
    List<Shelf> shelves();

    /** The finding of what is on that shelf, or of what says those words; run away from the window when it is {@link #far()}. */
    Supplier<List<T>> on(String shelf, String words);

    /** Whether finding goes far: a catalogue on the net, a disk to read. */
    default boolean far() {
      return false;
    }

    /**
     * The finding of what comes after the ones shown, when there is more where they came from; null when there is not.
     * Run away from the window, as far finding is. It is asked again while the cards leave room, until none come.
     */
    default Supplier<List<T>> more(String shelf, String words, List<T> shown) {
      return null;
    }

    /**
     * These are going to be seen: what only their cards say can be found now, of all of them at once. Asked when finding
     * goes far, away from the window and never of two lists together.
     */
    default void aboutToShow(List<T> things) {
    }

    String hint(String shelf, String words, int found);

    String nothing(String shelf, String words);

    Card card(T thing);

    /** Its pictures, with what a catalogue outside knows of it when one has said, or null. */
    List<Picture> pictures(T thing, KnowsAbout.About about);

    Detail detail(T thing, KnowsAbout.About about);

    /** The name the catalogues outside know it by, or null. */
    String known(T thing);

    /** Whether every card asks the catalogues outside, or only the one picked: asking costs a question each. */
    default boolean asksOnEveryCard() {
      return true;
    }

    /** Twice on a card, or the first of its doings. */
    void open(T thing);

    /** What a card of it dragged away carries, or null when it is not dragged. */
    default Object carried(T thing) {
      return null;
    }

    default JPopupMenu menu(T thing) {
      return null;
    }

    default JPopupMenu menuOfShelf(String shelf) {
      return null;
    }

    /** What narrows what the shelves show, under the search field. */
    default JComponent filters() {
      return null;
    }

    /** Under the shelves: a way to add to them. */
    default JComponent underShelves() {
      return null;
    }

    default void shownIn(Shelves<T> shelves) {
    }
  }

  /** A shelf: the heading of the group it begins, or null, its name, and how many are on it, or -1 when that is not known. */
  public record Shelf(String heading, String name, int count) {
  }

  /** What a card says: its name, a line under it, a word beside, and chips for what stands out. */
  public record Card(String name, String line, String tag, List<String> chips) {
  }

  /** What the one picked says on the right, before what the catalogues outside know of it. */
  public record Detail(String then, String what, List<Doing> doings, String status, Map<String, String> facts) {
  }

  public record Doing(String said, Runnable done) {
  }

  /**
   * A picture, made once, away from the window, kept under that key; until it is made, or when it cannot be, what is
   * shown {@code meanwhile}. One of a {@code window} is there to be read: shown as large as it is, from its corner.
   */
  public record Picture(String key, Callable<Image> made, Picture meanwhile, boolean window) {

    /** The picture at that address; one far away is kept, and what was kept of it is shown until it answers again. */
    public static Picture at(String address) {
      if (!address.startsWith("http")) return new Picture(address, () -> read(java.net.URI.create(address).toURL().openStream()), null, false);
      java.nio.file.Path kept = dev.plugdesk.app.Configuration.home().toPath().resolve("pictures")
          .resolve(Integer.toHexString(address.hashCode()) + "-" + address.substring(address.lastIndexOf('/') + 1));
      return new Picture(address, () -> {
        java.net.URLConnection connection = java.net.URI.create(address).toURL().openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        byte[] answered;
        try (var in = connection.getInputStream()) {
          answered = in.readAllBytes();
        }
        Image image = read(new java.io.ByteArrayInputStream(answered));
        if (image != null) {
          java.nio.file.Files.createDirectories(kept.getParent());
          java.nio.file.Files.write(kept, answered);
        }
        return image;
      }, java.nio.file.Files.exists(kept) ? at(kept.toUri().toString()) : null, false);
    }

    /** Read taking one pixel in so many of a huge one, a scan of a box thousands wide: none is shown that large. */
    private static Image read(java.io.InputStream from) throws java.io.IOException {
      try (from; javax.imageio.stream.ImageInputStream in = javax.imageio.ImageIO.createImageInputStream(from)) {
        java.util.Iterator<javax.imageio.ImageReader> readers = in == null ? null : javax.imageio.ImageIO.getImageReaders(in);
        if (readers == null || !readers.hasNext()) return null;
        javax.imageio.ImageReader reader = readers.next();
        try {
          reader.setInput(in);
          javax.imageio.ImageReadParam taking = reader.getDefaultReadParam();
          int every = Math.max(1, (int) Math.ceil(reader.getWidth(0) / (double) LARGEST));
          taking.setSourceSubsampling(every, every, 0, 0);
          return reader.read(0, taking);
        } finally {
          reader.dispose();
        }
      }
    }

    private static final int LARGEST = 1600;

    /** A picture drawn by Swing, which only draws on the window's thread. */
    public static Picture drawn(String key, Supplier<Image> drawing) {
      return new Picture(key, () -> {
        Image[] image = new Image[1];
        SwingUtilities.invokeAndWait(() -> image[0] = drawing.get());
        return image[0];
      }, null, false);
    }

    /** The same, a window's: what it shows is words and controls, which shrunk to fit could not be read. */
    public Picture ofAWindow() {
      return new Picture(key, made, meanwhile == null ? null : meanwhile.ofAWindow(), true);
    }

    /** The same, with {@code here} shown after whatever it already shows meanwhile. */
    public Picture or(Picture here) {
      return here == null ? this : new Picture(key, made, meanwhile == null ? here : meanwhile.or(here), window);
    }

    private boolean far() {
      return key.startsWith("http");
    }
  }

  private static final int CARD = 210;
  /** How narrow a card can be made by zooming out. */
  private static final int SMALLEST = 110;
  /** How wide a card has to be to say everything, and below which it says only its name. */
  private static final int SAYS_ALL = 190, SAYS_LITTLE = 150;
  private static final int GAP = 14;
  private static final int ASIDE = 280;
  /** Below this the one chosen gives its room to the cards, and a click on a card is what there is. */
  private static final int ROOM_FOR_ASIDE = 760;
  /** Below this a card is a line: its name and what stands out, the pictures left for wider. */
  private static final int ROOM_FOR_PICTURES = 600;
  /** How wide the picture of a card that is a line is. */
  private static final int THUMB = 56;
  private static final int AT_A_TIME = 60, ALL = Integer.MAX_VALUE;
  /** The least the shelves, the cards and the one chosen are left with. */
  private static final int RAIL = 140, MIDDLE = 200, PICKED = 212;

  private final Color ink = colour("Label.foreground", Color.DARK_GRAY);
  private final Color ground = colour("Panel.background", Color.LIGHT_GRAY);
  private final Color surface = colour("TextField.background", Color.WHITE);
  private final Color accent = colour("List.selectionBackground", Color.BLUE);
  private final Color onAccent = colour("List.selectionForeground", Color.WHITE);
  private final Color soft = mix(ink, ground, 0.45f);
  private final Color line = mix(ink, ground, 0.8f);
  private final Font base = UIManager.getFont("Label.font");

  private final Of<T> of;
  private final java.util.function.BiConsumer<String, JComponent> looking;
  private final Map<String, KnowsAbout.About> told = new HashMap<>();
  private final Map<String, Image> made = new HashMap<>();
  private final JTextField asked = new JTextField();
  private final JPanel rail = new JPanel(new GridBagLayout());
  private final JLabel heading = words("", 4f, Font.BOLD, ink);
  private final JLabel hint = words("", -1f, Font.PLAIN, soft);
  private final JPanel cards = new JPanel(new GridLayout(0, 3, GAP, GAP));
  private final JPanel picked = new JPanel(new GridBagLayout());
  private final JScrollPane scrolled = new JScrollPane(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
      JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
  private final JScrollPane scrolledAside = new JScrollPane(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
      JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
  private List<Shelf> shelves = List.of();
  private List<T> showing = List.of();
  /** What is being got ready away from the window: whatever is asked for meanwhile takes its place, and it is dropped. */
  private SwingWorker<List<T>, Void> coming;
  private final Object telling = new Object();
  /** Whether nothing came the last time more was brought. */
  private boolean noMore;
  /** The shelf and the words of what is laid out. */
  private List<String> laid = List.of();
  private String shelf;
  private T chosen;
  private int built = AT_A_TIME;
  private int asideWide = ASIDE;
  private boolean lines;
  private final JPanel top = new JPanel(new BorderLayout());
  private JComponent leftSide;
  private JComponent asideSide;
  private final JSplitPane outer = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
  private final JSplitPane inner = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
  /** How wide the person left the shelves and the one chosen, by moving their dividers; 0 until they do. */
  private int railAsked, asideAsked;
  /** The width it was last fitted to: a divider that moves in any other is being laid out, not moved. */
  private int fitted;
  private int columns = 3;
  private int wide = CARD;
  private int card = CARD;

  /**
   * @param looking where a picture of the thing so named is looked at closer: a window of the desk of its own
   */
  public Shelves(Of<T> of, String first, java.util.function.BiConsumer<String, JComponent> looking) {
    super(new BorderLayout());
    this.of = of;
    this.looking = looking;
    setBackground(ground);
    setPreferredSize(new Dimension(1150, 700));
    top.setOpaque(false);
    JComponent filters = of.filters();
    top.add(header(filters), BorderLayout.NORTH);
    if (filters != null) {
      filters.setOpaque(false);
      filters.setBorder(BorderFactory.createEmptyBorder(0, 16, 6, 16));
      filters.setLayout(new Rows());
      top.add(filters, BorderLayout.CENTER);
    }
    top.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, line));
    add(top, BorderLayout.NORTH);
    inner.setLeftComponent(middle());
    inner.setRightComponent(aside());
    inner.setResizeWeight(1);
    outer.setLeftComponent(left());
    outer.setRightComponent(inner);
    for (JSplitPane split : List.of(outer, inner)) {
      split.setBorder(null);
      split.setOpaque(false);
      split.setDividerSize(6);
      split.setContinuousLayout(true);
    }
    outer.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, moved -> {
      if (byHand()) railAsked = outer.getDividerLocation();
    });
    inner.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, moved -> {
      if (byHand()) asideAsked = inner.getWidth() - inner.getDividerLocation() - inner.getDividerSize();
    });
    asideSide.addComponentListener(new ComponentAdapter() {
      public void componentResized(ComponentEvent resized) {
        int aside = Math.max(160, asideSide.getWidth() - 52);
        if (aside == asideWide) return;
        asideWide = aside;
        lay();
      }
    });
    add(outer, BorderLayout.CENTER);
    addComponentListener(new ComponentAdapter() {
      public void componentResized(ComponentEvent resized) {
        fit(getWidth());
      }
    });
    asked.getDocument().addDocumentListener(new DocumentListener() {
      public void insertUpdate(DocumentEvent e) { again(); }
      public void removeUpdate(DocumentEvent e) { again(); }
      public void changedUpdate(DocumentEvent e) { again(); }
    });
    of.shownIn(this);
    shelf(first);
  }

  /** The names of the cards it shows now. */
  public List<String> shown() {
    return java.util.Arrays.stream(cards.getComponents()).map(Component::getName).filter(java.util.Objects::nonNull).toList();
  }

  public String words() {
    return asked.getText().trim();
  }

  public void type(String words) {
    asked.setText(words);
  }

  public String shelf() {
    return shelf;
  }

  public void shelf(String shelf) {
    this.shelf = shelf;
    again();
  }

  /**
   * Found again: another shelf, other words, other filters, a shelf that changed. It is laid out from the top, unless
   * the same search finds the same cards.
   */
  public void again() {
    if (coming != null) coming.cancel(true);
    heading.setText(words().isEmpty() ? shelf : "Found");
    hint.setText("Looking…");
    ready(of.on(shelf, words()), laid.equals(asked()) ? Math.max(AT_A_TIME, built) : AT_A_TIME, true);
  }

  /** Its owner learnt more of what the shelf shows: that, laid out where it was, instead of what was being found. */
  public void now(List<T> things) {
    // Not interrupted: what is being got ready may be of the same things.
    if (coming != null) coming.cancel(false);
    ready(() -> things, built, false);
  }

  /** The next cards of what was found, or what comes after it from where it came. */
  private void goOn() {
    if (coming != null) return;
    List<T> before = showing;
    if (built < before.size()) {
      ready(() -> before, built + AT_A_TIME, false);
      return;
    }
    Supplier<List<T>> more = noMore ? null : of.more(shelf, words(), before);
    if (more == null) return;
    hint.setText("Bringing more…");
    ready(() -> java.util.stream.Stream.concat(before.stream(), more.get().stream()).toList(), ALL, false);
  }

  private List<String> asked() {
    return java.util.Arrays.asList(shelf, words());
  }

  /** Those things, with what so many of their cards say, away from the window when that goes far; and then laid out. */
  private void ready(Supplier<List<T>> things, int cards, boolean anew) {
    if (!of.far() && cards != ALL) {
      coming = null;
      layOut(things.get(), cards, anew);
      return;
    }
    coming = new SwingWorker<>() {
      protected List<T> doInBackground() {
        List<T> found = things.get();
        synchronized (telling) {
          if (of.far() && !isCancelled()) of.aboutToShow(found.stream().limit(cards).toList());
        }
        return found;
      }

      protected void done() {
        if (coming != this) return;
        coming = null;
        try {
          layOut(get(), cards, anew);
        } catch (Exception failed) {
          Throwable cause = failed;
          while (cause.getCause() != null) cause = cause.getCause();
          layOut(anew ? List.of() : showing, cards, anew);
          hint.setText("Could not look: " + (cause.getMessage() == null ? cause : cause.getMessage()));
        }
      }
    };
    coming.execute();
  }

  private void layOut(List<T> things, int cards, boolean anew) {
    noMore = cards == ALL && things.size() == showing.size();
    showing = things;
    built = Math.min(cards, Math.max(AT_A_TIME, things.size()));
    List<String> before = shown(), after = seen().stream().map(thing -> of.card(thing).name()).toList();
    int both = Math.min(before.size(), after.size());
    boolean fromTop = anew && !(laid.equals(asked()) && before.subList(0, both).equals(after.subList(0, both)));
    laid = asked();
    lay(fromTop);
  }

  private List<T> seen() {
    return showing.stream().limit(built).toList();
  }

  private static final String KEPT = "shelves.";

  /** How the person left the shelves of any window that has them: what is looked at, how big, and with how much room. */
  public static final class Left implements WindowInside {
    @Override
    public void keep(JComponent window, Map<String, String> kept) {
      Shelves<?> shelves = in(window);
      if (shelves == null) return;
      kept.put(KEPT + "shelf", shelves.shelf);
      kept.put(KEPT + "words", shelves.words());
      kept.put(KEPT + "card", String.valueOf(shelves.card));
      if (shelves.railAsked > 0) kept.put(KEPT + "rail", String.valueOf(shelves.railAsked));
      if (shelves.asideAsked > 0) kept.put(KEPT + "aside", String.valueOf(shelves.asideAsked));
    }

    @Override
    public void bringBack(JComponent window, Map<String, String> kept) {
      Shelves<?> shelves = in(window);
      if (shelves != null && kept.containsKey(KEPT + "shelf")) shelves.bringBack(kept);
    }

    private static Shelves<?> in(Container window) {
      if (window instanceof Shelves<?> shelves) return shelves;
      return java.util.Arrays.stream(window.getComponents()).filter(Container.class::isInstance)
          .map(inside -> in((Container) inside)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }
  }

  private void bringBack(Map<String, String> kept) {
    card = Math.max(SMALLEST, number(kept, "card", card));
    railAsked = number(kept, "rail", 0);
    asideAsked = number(kept, "aside", 0);
    if (getWidth() > 0) {
      fit(getWidth());
      columnsFor(scrolled.getViewport().getWidth());
    }
    String was = kept.get(KEPT + "shelf"), words = kept.getOrDefault(KEPT + "words", "");
    if (of.shelves().stream().anyMatch(one -> one.name().equals(was))) shelf = was;
    if (words.equals(asked.getText())) again();
    else type(words);
  }

  private static int number(Map<String, String> kept, String name, int otherwise) {
    try {
      return Integer.parseInt(kept.get(KEPT + name));
    } catch (NumberFormatException none) {
      return otherwise;
    }
  }

  private void lay() {
    lay(false);
  }

  /** One line: the name, the field to find by, and the arrow that folds the filters away; what each is, in its tooltip. */
  private JComponent header(JComponent filters) {
    asked.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
    asked.setBackground(surface);
    asked.setFont(base.deriveFont(base.getSize2D() + 1));
    asked.setToolTipText(of.finding());
    Plate field = new Plate(surface, soft, 6, 1);
    field.setLayout(new BorderLayout());
    field.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
    field.add(asked);
    field.setPreferredSize(new Dimension(0, 32));
    JPanel header = new JPanel(new BorderLayout(16, 0));
    header.setOpaque(false);
    header.setBorder(BorderFactory.createEmptyBorder(10, 20, 8, 20));
    JLabel name = words(of.title(), 5f, Font.BOLD, ink);
    name.setToolTipText(of.subtitle());
    header.add(name, BorderLayout.WEST);
    header.add(field, BorderLayout.CENTER);
    if (filters != null) header.add(folder("Filters", filters), BorderLayout.EAST);
    return header;
  }


  /** The name with an arrow, which a click on folds that away and brings it back. */
  private JComponent folder(String named, JComponent folded) {
    JLabel arrow = words("\u25BE  " + named, -1f, Font.BOLD, soft);
    arrow.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
    arrow.setToolTipText("Hide or show the " + named.toLowerCase());
    arrow.addMouseListener(new MouseAdapter() {
      public void mouseClicked(MouseEvent click) {
        folded.setVisible(!folded.isVisible());
        arrow.setText((folded.isVisible() ? "\u25BE  " : "\u25B8  ") + named);
        top.revalidate();
      }
    });
    return arrow;
  }


  private JComponent left() {
    rail.setOpaque(false);
    JPanel left = new JPanel(new BorderLayout());
    leftSide = left;
    left.setOpaque(false);
    left.setPreferredSize(new Dimension(250, 0));
    left.setMinimumSize(new Dimension(RAIL, 0));
    JPanel atTop = new JPanel(new BorderLayout());
    atTop.setOpaque(false);
    atTop.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 4));
    atTop.add(rail, BorderLayout.NORTH);
    JScrollPane scrolling = new JScrollPane(atTop, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    scrolling.setBorder(null);
    scrolling.setOpaque(false);
    scrolling.getViewport().setOpaque(false);
    scrolling.getVerticalScrollBar().setUnitIncrement(24);
    left.add(scrolling, BorderLayout.CENTER);
    return left;
  }

  private JComponent middle() {
    JPanel middle = new JPanel(new BorderLayout());
    middle.setMinimumSize(new Dimension(MIDDLE, 0));
    middle.setOpaque(false);
    JPanel said = stack(2, heading, hint);
    JPanel zoom = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
    zoom.setOpaque(false);
    zoom.add(plain("\u2212", () -> zoom(1)));
    zoom.add(plain("+", () -> zoom(-1)));
    for (Component each : zoom.getComponents()) ((JComponent) each).setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
    ((JComponent) zoom.getComponent(0)).setToolTipText("Smaller cards, more of them");
    ((JComponent) zoom.getComponent(1)).setToolTipText("Bigger cards");
    JPanel titled = new JPanel(new BorderLayout());
    titled.setOpaque(false);
    titled.add(said, BorderLayout.CENTER);
    titled.add(zoom, BorderLayout.EAST);
    titled.setBorder(BorderFactory.createEmptyBorder(10, 20, 4, 20));
    middle.add(titled, BorderLayout.NORTH);
    cards.setOpaque(false);
    JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    top.setBorder(BorderFactory.createEmptyBorder(8, 20, 24, 20));
    top.add(cards, BorderLayout.NORTH);
    scrolled.setViewportView(top);
    scrolled.setBorder(null);
    scrolled.setOpaque(false);
    scrolled.getViewport().setOpaque(false);
    scrolled.getVerticalScrollBar().setUnitIncrement(24);
    scrolled.getVerticalScrollBar().addAdjustmentListener(moved -> {
      javax.swing.JScrollBar bar = scrolled.getVerticalScrollBar();
      if (moved.getValueIsAdjusting() || bar.getValue() == 0 || bar.getValue() + 2 * bar.getVisibleAmount() < bar.getMaximum()) return;
      goOn();
    });
    scrolled.getViewport().addComponentListener(new ComponentAdapter() {
      public void componentResized(ComponentEvent resized) {
        columnsFor(resized.getComponent().getWidth());
        fill();
      }
    });
    middle.add(scrolled, BorderLayout.CENTER);
    return middle;
  }

  private boolean byHand() {
    return fitted == getWidth() && java.awt.EventQueue.getCurrentEvent() instanceof java.awt.event.InputEvent;
  }

  /**
   * Each part as wide as the person left it, or else as the width given leaves it: the shelves and the one chosen
   * narrow before the cards lose a column, and in a narrow window the one chosen goes, its doings still in a card's
   * menu and its twice-click.
   */
  private void fit(int width) {
    boolean roomForAside = width >= ROOM_FOR_ASIDE;
    int room = width - MIDDLE - outer.getDividerSize() - (roomForAside ? PICKED + inner.getDividerSize() : 0);
    int rail = Math.max(RAIL, Math.min(room, railAsked > 0 ? railAsked : width >= 1100 ? 250 : width >= 850 ? 210 : 180));
    int aside = Math.max(PICKED, Math.min(room + PICKED - rail,
        asideAsked > 0 ? asideAsked : Math.max(200, Math.min(ASIDE, width / 4)) + 52));
    fitted = 0;
    outer.setDividerLocation(rail);
    if (roomForAside != (inner.getRightComponent() != null)) inner.setRightComponent(roomForAside ? asideSide : null);
    if (roomForAside)
      inner.setDividerLocation(width - rail - outer.getDividerSize() - inner.getDividerSize() - aside);
    fitted = width;
    top.revalidate();
    revalidate();
    SwingUtilities.invokeLater(top::revalidate);
    if (lines == width < ROOM_FOR_PICTURES) return;
    lines = width < ROOM_FOR_PICTURES;
    lay();
  }

  /** As many columns as cards of the size asked for fit in that width, each as wide as shares it. */
  private void columnsFor(int width) {
    int room = width - 40;
    int fit = Math.max(1, (room + GAP) / (card + GAP));
    int each = (room - GAP * (fit - 1)) / fit;
    if (fit == columns && each == wide) return;
    columns = fit;
    wide = each;
    lay();
  }

  /** A column more or less, the cards as wide as that leaves them; as small as they go, no more columns. */
  private void zoom(int columnsMore) {
    int room = scrolled.getViewport().getWidth() - 40;
    int want = Math.max(1, columns + columnsMore);
    int each = (room - GAP * (want - 1)) / want;
    if (each < SMALLEST) return;
    card = each;
    columnsFor(scrolled.getViewport().getWidth());
  }

  private JComponent aside() {
    picked.setOpaque(false);
    picked.setBorder(BorderFactory.createEmptyBorder(16, 20, 24, 20));
    JPanel aside = new JPanel(new BorderLayout());
    asideSide = aside;
    aside.setBackground(surface);
    aside.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, line));
    JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    top.add(picked, BorderLayout.NORTH);
    scrolledAside.setViewportView(top);
    scrolledAside.setBorder(null);
    scrolledAside.setOpaque(false);
    scrolledAside.getViewport().setOpaque(false);
    scrolledAside.getVerticalScrollBar().setUnitIncrement(24);
    aside.add(scrolledAside);
    aside.setPreferredSize(new Dimension(ASIDE + 52, 0));
    aside.setMinimumSize(new Dimension(PICKED, 0));
    return aside;
  }

  /**
   * Laid out again, from the top or where it was: the cards where they were, and the chosen one where it was if it is
   * still that one.
   */
  private void lay(boolean fromTop) {
    T before = chosen;
    int cardsAt = fromTop ? 0 : scrolled.getVerticalScrollBar().getValue();
    int asideAt = fromTop ? 0 : scrolledAside.getVerticalScrollBar().getValue();
    String words = words();
    heading.setText(words.isEmpty() ? shelf : "Found");
    if (coming == null) hint.setText(of.hint(shelf, words, showing.size()));
    rail();
    List<T> seen = seen();
    if (chosen != null && !showing.contains(chosen)) chosen = before = theSameAs(chosen, seen);
    if (chosen == null) chosen = showing.isEmpty() ? null : showing.getFirst();
    cards.setLayout(new GridLayout(0, lines ? 1 : columns, GAP, lines ? 6 : GAP));
    cards.removeAll();
    seen.forEach(thing -> cards.add(card(thing)));
    if (showing.isEmpty() && coming == null) cards.add(words(of.nothing(shelf, words), 0f, Font.PLAIN, soft));
    cards.revalidate();
    cards.repaint();
    pick(chosen);
    boolean asideStays = chosen == before;
    SwingUtilities.invokeLater(() -> {
      scrolled.getVerticalScrollBar().setValue(cardsAt);
      scrolledAside.getVerticalScrollBar().setValue(asideStays ? asideAt : 0);
      fill();
    });
  }

  /** With cards too few to scroll there is no reaching the rest, so it comes until they are enough or no more does. */
  private void fill() {
    int room = scrolled.getViewport().getHeight();
    if (room > 0 && scrolled.getViewport().getView().getPreferredSize().height <= room) goOn();
  }

  private void rail() {
    rail.removeAll();
    shelves = of.shelves();
    GridBagConstraints below = below(2);
    for (Shelf one : shelves) {
      if (one.heading() != null) {
        JLabel heading = words(one.heading().toUpperCase(), -2f, Font.BOLD, soft);
        heading.setBorder(BorderFactory.createEmptyBorder(rail.getComponentCount() == 0 ? 0 : 14, 12, 4, 12));
        rail.add(heading, below);
      }
      rail.add(row(one), below);
    }
    JComponent under = of.underShelves();
    if (under != null) {
      rail.add(Box.createVerticalStrut(12), below);
      under.setOpaque(false);
      under.setPreferredSize(new Dimension(0, under.getPreferredSize().height));
      under.setMinimumSize(under.getPreferredSize());
      rail.add(under, below);
    }
    rail.revalidate();
    rail.repaint();
  }

  private JComponent row(Shelf one) {
    boolean on = one.name().equals(shelf) && asked.getText().isBlank();
    Plate row = new Plate(on ? accent : null, null, 6, 0);
    row.setLayout(new BorderLayout(8, 0));
    row.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
    row.setPreferredSize(new Dimension(0, 36));
    row.setMinimumSize(row.getPreferredSize());
    row.add(words(one.name(), 0f, on ? Font.BOLD : Font.PLAIN, on ? onAccent : ink), BorderLayout.CENTER);
    if (one.count() >= 0) row.add(words(String.valueOf(one.count()), -1f, Font.PLAIN, on ? onAccent : soft), BorderLayout.EAST);
    listen(row, new MouseAdapter() {
      public void mousePressed(MouseEvent press) {
        menu(press, of.menuOfShelf(one.name()));
      }

      public void mouseReleased(MouseEvent release) {
        menu(release, of.menuOfShelf(one.name()));
      }

      public void mouseClicked(MouseEvent click) {
        if (!SwingUtilities.isLeftMouseButton(click)) return;
        asked.setText("");
        shelf(one.name());
      }
    });
    return row;
  }

  private JComponent card(T thing) {
    Card said = of.card(thing);
    Plate card = new Plate(surface, thing == chosen ? accent : line, 8, 2);
    card.setName(said.name());
    card.setLayout(new BorderLayout(8, 0));
    JLabel name = words(said.name(), 1f, Font.BOLD, ink);
    name.setToolTipText(said.name());
    JPanel tags = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
    tags.setOpaque(false);
    if (said.tag() != null) tags.add(words(said.tag(), -2f, Font.PLAIN, soft));
    said.chips().forEach(chip -> tags.add(chip(chip, tags.getComponentCount() > 0)));
    if (lines) {
      card.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 10));
      name.setPreferredSize(new Dimension(0, name.getPreferredSize().height));
      card.add(new Shot(frames(thing, of.asksOnEveryCard() || thing == chosen).stream().limit(1).toList(), THUMB, null), BorderLayout.WEST);
      card.add(name, BorderLayout.CENTER);
      JPanel centred = new JPanel(new GridBagLayout());
      centred.setOpaque(false);
      centred.add(tags);
      card.add(centred, BorderLayout.EAST);
    } else {
      card.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
      card.add(new Shot(frames(thing, of.asksOnEveryCard() || thing == chosen), wide - 4, null), BorderLayout.NORTH);
      name.setPreferredSize(new Dimension(wide - 28, name.getPreferredSize().height));
      // The smaller the card, the less it says: the line goes first, then what stands out, and the name gets smaller.
      if (wide < SAYS_LITTLE) name.setFont(name.getFont().deriveFont(base.getSize2D() - 1));
      JPanel told = stack(4, name);
      if (said.line() != null && wide >= SAYS_ALL) told.add(wrapped(said.line(), wide - 28, -1f, soft), below(4));
      tags.setPreferredSize(new Dimension(wide - 28, tags.getPreferredSize().height));
      if (wide >= SAYS_LITTLE) told.add(tags, below(0));
      told.setBorder(wide >= SAYS_ALL ? BorderFactory.createEmptyBorder(10, 10, 12, 10)
          : BorderFactory.createEmptyBorder(5, 8, 6, 8));
      card.add(told, BorderLayout.CENTER);
    }
    listen(card, new MouseAdapter() {
      private java.awt.Point from;
      private boolean dragged;

      public void mousePressed(MouseEvent press) {
        from = SwingUtilities.isLeftMouseButton(press) ? press.getPoint() : null;
        dragged = false;
        menuOf(thing, press);
      }

      public void mouseDragged(MouseEvent drag) {
        if (from == null || from.distance(drag.getPoint()) <= java.awt.dnd.DragSource.getDragThreshold()) return;
        from = null;
        Object carried = of.carried(thing);
        dragged = carried != null;
        if (dragged) carry(card, drag, new Carried(carried));
      }

      public void mouseReleased(MouseEvent release) {
        menuOf(thing, release);
      }

      public void mouseClicked(MouseEvent click) {
        if (dragged || !SwingUtilities.isLeftMouseButton(click)) return;
        if (click.getClickCount() == 2) of.open(thing);
        else choose(thing);
      }
    });
    return card;
  }

  private static void carry(JComponent card, MouseEvent drag, Transferable carried) {
    TransferHandler handler = new TransferHandler() {
      public int getSourceActions(JComponent from) {
        return COPY;
      }

      protected Transferable createTransferable(JComponent from) {
        return carried;
      }
    };
    // A card that is a long line shows its beginning, not all of it too small to read.
    int width = Math.min(card.getWidth(), 5 * card.getHeight());
    double scale = Math.min(0.5, 120.0 / Math.max(1, Math.max(width, card.getHeight())));
    BufferedImage small = new BufferedImage(Math.max(1, (int) (width * scale)), Math.max(1, (int) (card.getHeight() * scale)),
        BufferedImage.TYPE_INT_ARGB);
    Graphics2D pen = small.createGraphics();
    pen.scale(scale, scale);
    card.paint(pen);
    pen.dispose();
    handler.setDragImage(small);
    if (!java.awt.dnd.DragSource.isDragImageSupported() && !java.awt.GraphicsEnvironment.isHeadless()) new Following(card, small);
    card.setTransferHandler(handler);
    // A handler makes it take what is dropped on it too, which is for what holds the gallery.
    card.setDropTarget(null);
    handler.exportAsDrag(card, drag, TransferHandler.COPY);
  }

  /** Its menu, where it was asked for, with it chosen: choosing lays the cards out anew, so the menu hangs from the whole. */
  private void menuOf(T thing, MouseEvent asking) {
    if (!asking.isPopupTrigger()) return;
    java.awt.Point at = SwingUtilities.convertPoint(asking.getComponent(), asking.getPoint(), this);
    choose(thing);
    JPopupMenu menu = of.menu(thing);
    if (menu != null) menu.show(this, at.x, at.y);
  }

  private void choose(T thing) {
    if (thing == chosen) return;
    chosen = thing;
    lay();
  }

  private static void menu(MouseEvent event, JPopupMenu menu) {
    if (event.isPopupTrigger() && menu != null) menu.show(event.getComponent(), event.getX(), event.getY());
  }

  private JComponent chip(String said, boolean spaced) {
    Plate chip = new Plate(ink, null, 9, 0);
    chip.setLayout(new BorderLayout());
    chip.setBorder(BorderFactory.createEmptyBorder(1, 8, 1, 8));
    chip.add(words(said, -2f, Font.BOLD, surface));
    JPanel around = new JPanel(new BorderLayout());
    around.setOpaque(false);
    around.setBorder(BorderFactory.createEmptyBorder(0, spaced ? 8 : 0, 0, 0));
    around.add(chip);
    return around;
  }

  /** Which of the ones seen has the name that one had: the same thing, found again after the shelves changed. */
  private T theSameAs(T was, List<T> seen) {
    String name = of.card(was).name();
    return seen.stream().filter(one -> of.card(one).name().equals(name)).findFirst().orElse(null);
  }

  private void pick(T thing) {
    picked.removeAll();
    if (thing != null) {
      KnowsAbout.About about = told(thing, true);
      Detail detail = of.detail(thing, about);
      GridBagConstraints below = below(14);
      picked.add(new Shot(frames(thing, true), asideWide, this::look), below);
      picked.add(stack(4, words(of.card(thing).name(), 6f, Font.BOLD, ink),
          wrapped(detail.then() == null ? "" : detail.then(), asideWide, -1f, soft)), below);
      if (detail.what() != null) picked.add(wrapped(detail.what(), asideWide, 0f, ink), below);
      if (about != null && about.said() != null)
        picked.add(wrapped("“" + about.said() + "”", asideWide, -1f, soft), below);
      JPanel buttons = new JPanel(new Rows(asideWide, 0, 8));
      buttons.setOpaque(false);
      for (Doing doing : detail.doings()) {
        if (buttons.getComponentCount() > 0) buttons.add(Box.createHorizontalStrut(8));
        buttons.add(buttons.getComponentCount() == 0 ? primary(doing.said(), doing.done()) : plain(doing.said(), doing.done()));
      }
      JPopupMenu menu = of.menu(thing);
      if (menu != null) {
        if (buttons.getComponentCount() > 0) buttons.add(Box.createHorizontalStrut(8));
        JButton more = plain("More…", null);
        more.addActionListener(e -> menu.show(more, 0, more.getHeight()));
        buttons.add(more);
      }
      picked.add(buttons, below);
      if (detail.status() != null) picked.add(wrapped(detail.status(), asideWide, -1f, soft), below);
      JPanel facts = new JPanel(new GridBagLayout());
      facts.setOpaque(false);
      facts.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, line),
          BorderFactory.createEmptyBorder(12, 0, 0, 0)));
      detail.facts().forEach((what, is) -> fact(facts, what, is));
      if (about != null) about.facts().forEach((what, is) -> fact(facts, what, is));
      picked.add(facts, below);
      if (about != null && about.more() != null)
        picked.add(stack(6, words("NOTES", -2f, Font.BOLD, soft), wrapped(about.more(), asideWide, -1f, ink)), below);
      if (about != null && !about.links().isEmpty()) {
        JPanel links = stack(6, words("READ MORE", -2f, Font.BOLD, soft));
        about.links().forEach((what, to) -> links.add(link(what, to), below(6)));
        picked.add(links, below);
      }
    }
    picked.revalidate();
    picked.repaint();
  }

  /**
   * What the catalogues outside know of it, once one has answered; until then nothing, and, when asked to, the asking goes
   * on away from the window, which is laid out again with the answer.
   */
  private KnowsAbout.About told(T thing, boolean ask) {
    String known = of.known(thing);
    if (known == null || told.containsKey(known) || !ask) return known == null ? null : told.get(known);
    told.put(known, null);
    new SwingWorker<KnowsAbout.About, Void>() {
      protected KnowsAbout.About doInBackground() {
        for (KnowsAbout catalogue : dev.plugdesk.app.Plugins.live(KnowsAbout.class)) {
          KnowsAbout.About about = catalogue.about(known);
          if (about != null) return about;
        }
        return null;
      }

      protected void done() {
        try {
          told.put(known, get());
        } catch (Exception nobodyKnows) {
          return;
        }
        lay();
      }
    }.execute();
    return null;
  }

  private List<Picture> frames(T thing, boolean ask) {
    return of.pictures(thing, told(thing, ask));
  }

  /** The first of that picture and what stands for it meanwhile that is made, each made as it is asked for. */
  private Picture ready(Picture picture) {
    for (Picture one = picture; one != null; one = one.meanwhile()) if (made(one) != null) return one;
    return null;
  }

  /**
   * The picture, once it is made; it is made away from the window the first time it is asked for, what is here never
   * waiting behind what is far.
   */
  private Image made(Picture picture) {
    if (!made.containsKey(picture.key())) {
      made.put(picture.key(), null);
      (picture.far() ? FAR : NEAR).execute(() -> {
        Image image;
        try {
          image = picture.made().call();
        } catch (Exception | OutOfMemoryError cannotBeHad) {
          image = null;
        }
        Image had = image;
        SwingUtilities.invokeLater(() -> {
          if (had != null) {
            made.put(picture.key(), had);
            repaint();
            return;
          }
          // Not had this time - a server slow to answer, a connection dropped: asked again in a while, if still shown.
          javax.swing.Timer again = new javax.swing.Timer(AGAIN_MILLIS, e -> {
            made.remove(picture.key());
            repaint();
          });
          again.setRepeats(false);
          again.start();
        });
      });
    }
    return made.get(picture.key());
  }

  private static final java.util.concurrent.Executor NEAR = makers(2), FAR = makers(6);
  private static final int AGAIN_MILLIS = 15_000;

  private static java.util.concurrent.Executor makers(int many) {
    return java.util.concurrent.Executors.newFixedThreadPool(many, making -> {
      Thread maker = new Thread(making, "picture maker");
      maker.setDaemon(true);
      return maker;
    });
  }

  /** That picture in a window of its own, to be looked into. */
  private void look(Image image) {
    BufferedImage picture = new BufferedImage(image.getWidth(null), image.getHeight(null), BufferedImage.TYPE_INT_ARGB);
    Graphics2D pen = picture.createGraphics();
    pen.drawImage(image, 0, 0, null);
    pen.dispose();
    looking.accept(of.card(chosen).name(), Widgets.zooming(picture));
  }

  private JComponent link(String said, String to) {
    JLabel link = words("<html><u>" + said + "</u></html>", -1f, Font.BOLD, ink);
    link.setPreferredSize(new Dimension(Math.min(asideWide, link.getPreferredSize().width), link.getPreferredSize().height));
    link.setToolTipText(to);
    link.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
    link.addMouseListener(new MouseAdapter() {
      public void mouseClicked(MouseEvent click) {
        try {
          java.awt.Desktop.getDesktop().browse(java.net.URI.create(to));
        } catch (Exception noBrowser) {
          // The address stays in its tooltip.
        }
      }
    });
    return link;
  }

  private void fact(JPanel facts, String what, String is) {
    JLabel said = words(what, -1f, Font.PLAIN, soft);
    said.setPreferredSize(new Dimension(84, said.getPreferredSize().height));
    facts.add(said, new GridBagConstraints(0, GridBagConstraints.RELATIVE, 1, 1, 0, 0,
        GridBagConstraints.NORTHWEST, GridBagConstraints.NONE, new Insets(0, 0, 8, 12), 0, 0));
    facts.add(wrapped(is, asideWide - 96, -1f, ink), new GridBagConstraints(1, GridBagConstraints.RELATIVE, 1, 1, 1, 0,
        GridBagConstraints.NORTHWEST, GridBagConstraints.HORIZONTAL, new Insets(0, 0, 8, 0), 0, 0));
  }

  private JButton primary(String said, Runnable doing) {
    return button(said, doing, accent, null, onAccent);
  }

  private JButton plain(String said, Runnable doing) {
    return button(said, doing, surface, soft, ink);
  }

  private JButton button(String said, Runnable doing, Color fill, Color outline, Color writing) {
    JButton button = new JButton(said) {
      protected void paintComponent(Graphics pen) {
        Graphics2D g = smooth(pen);
        g.setColor(getModel().isRollover() ? mix(fill, ink, 0.12f) : fill);
        g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
        if (outline != null) {
          g.setColor(outline);
          g.setStroke(new BasicStroke(1.5f));
          g.draw(new RoundRectangle2D.Float(0.75f, 0.75f, getWidth() - 1.5f, getHeight() - 1.5f, 12, 12));
        }
        g.dispose();
        super.paintComponent(pen);
      }
    };
    button.setContentAreaFilled(false);
    button.setBorderPainted(false);
    button.setFocusPainted(false);
    button.setOpaque(false);
    button.setRolloverEnabled(true);
    button.setForeground(writing);
    button.setFont(base.deriveFont(Font.BOLD));
    button.setBorder(BorderFactory.createEmptyBorder(5, outline == null ? 14 : 10, 5, outline == null ? 14 : 10));
    if (doing != null) button.addActionListener(e -> doing.run());
    return button;
  }

  private JLabel words(String said, float bigger, int style, Color colour) {
    JLabel words = new JLabel(said);
    words.setFont(base.deriveFont(style, base.getSize2D() + bigger));
    words.setForeground(colour);
    return words;
  }

  private JTextArea wrapped(String text, int wide, float bigger, Color colour) {
    JTextArea words = new JTextArea();
    ((javax.swing.text.DefaultCaret) words.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
    words.setText(text);
    words.setLineWrap(true);
    words.setWrapStyleWord(true);
    words.setEditable(false);
    words.setFocusable(false);
    words.setOpaque(false);
    words.setBorder(null);
    words.setMargin(new Insets(0, 0, 0, 0));
    words.setForeground(colour);
    words.setFont(base.deriveFont(base.getSize2D() + bigger));
    words.setSize(wide, Short.MAX_VALUE);
    words.setPreferredSize(new Dimension(wide, words.getPreferredSize().height));
    return words;
  }

  private static JPanel stack(int gap, JComponent... parts) {
    JPanel stack = new JPanel(new GridBagLayout());
    stack.setOpaque(false);
    for (JComponent part : parts) stack.add(part, below(gap));
    return stack;
  }

  private static GridBagConstraints below(int gap) {
    return new GridBagConstraints(0, GridBagConstraints.RELATIVE, 1, 1, 1, 0, GridBagConstraints.WEST,
        GridBagConstraints.HORIZONTAL, new Insets(0, 0, gap, 0), 0, 0);
  }

  /** A click anywhere on it is a click on it, the words included; a picture says for itself what a click on it is. */
  private static void listen(Component component, MouseAdapter listener) {
    if (component instanceof Shelves<?>.Shot) return;
    component.addMouseListener(listener);
    component.addMouseMotionListener(listener);
    if (component instanceof Container inside) for (Component part : inside.getComponents()) listen(part, listener);
  }

  /** A colour of the look being worn, whichever that is when it is painted. */
  private static final class Worn extends Color {
    private final transient Supplier<Color> now;

    private Worn(Supplier<Color> now) {
      super(0);
      this.now = now;
    }

    @Override
    public int getRGB() {
      return now.get().getRGB();
    }
  }

  private static Color colour(String key, Color otherwise) {
    return new Worn(() -> Optional.ofNullable(UIManager.getColor(key)).orElse(otherwise));
  }

  private static Color mix(Color one, Color other, float ofOther) {
    return new Worn(() -> new Color(Math.round(one.getRed() * (1 - ofOther) + other.getRed() * ofOther),
        Math.round(one.getGreen() * (1 - ofOther) + other.getGreen() * ofOther),
        Math.round(one.getBlue() * (1 - ofOther) + other.getBlue() * ofOther)));
  }

  private static Graphics2D smooth(Graphics pen) {
    Graphics2D g = (Graphics2D) pen.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    return g;
  }

  /**
   * Things in a row that goes on in another row when the width runs out, and is as tall as its rows: what FlowLayout
   * does when laying out, said also when asked how big it wants to be.
   */
  private static final class Rows extends FlowLayout {
    /** As wide as that, or, when 0, as wide as what holds it. */
    private final int wide;

    Rows() {
      this(0, 8, 2);
    }

    Rows(int wide, int across, int down) {
      super(LEADING, across, down);
      this.wide = wide;
    }

    public Dimension preferredLayoutSize(Container target) {
      return wrapped(target, true);
    }

    public Dimension minimumLayoutSize(Container target) {
      return wrapped(target, false);
    }

    private Dimension wrapped(Container target, boolean preferred) {
      synchronized (target.getTreeLock()) {
        int width = wide > 0 ? wide : target.getWidth();
        for (Container up = target.getParent(); width == 0 && up != null; up = up.getParent()) width = up.getWidth();
        Insets insets = target.getInsets();
        int room = (width == 0 ? Integer.MAX_VALUE / 2 : width) - insets.left - insets.right - 2 * getHgap();
        int rowWide = 0, rowHigh = 0, wide = 0, high = 0;
        for (Component part : target.getComponents()) {
          if (!part.isVisible()) continue;
          Dimension size = preferred ? part.getPreferredSize() : part.getMinimumSize();
          if (rowWide > 0 && rowWide + size.width > room) {
            wide = Math.max(wide, rowWide);
            high += rowHigh + getVgap();
            rowWide = 0;
            rowHigh = 0;
          }
          rowWide += size.width + getHgap();
          rowHigh = Math.max(rowHigh, size.height);
        }
        return new Dimension(Math.min(Math.max(wide, rowWide), room) + insets.left + insets.right,
            high + rowHigh + 2 * getVgap() + insets.top + insets.bottom);
      }
    }
  }

  /** A panel painted as a rounded plate: filled, outlined, or both. */
  private static final class Plate extends JPanel {
    private final Color fill;
    private final Color outline;
    private final int arc;
    private final float thick;

    Plate(Color fill, Color outline, int radius, float thick) {
      this.fill = fill;
      this.outline = outline;
      this.arc = radius * 2;
      this.thick = thick;
      setOpaque(false);
    }

    protected void paintComponent(Graphics pen) {
      Graphics2D g = smooth(pen);
      if (fill != null) {
        g.setColor(fill);
        g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), arc, arc));
      }
      if (outline != null && thick > 0) {
        g.setColor(outline);
        g.setStroke(new BasicStroke(thick));
        g.draw(new RoundRectangle2D.Float(thick / 2, thick / 2, getWidth() - thick, getHeight() - thick, arc, arc));
      }
      g.dispose();
    }
  }

  /**
   * Pictures sixteen by nine, one at a time, each fitted inside; with more than one, arrows at the sides go through
   * them. A click elsewhere looks closer at the one shown, or, where nothing is said, is a click on what holds it. A
   * small picture is pixels, and is scaled as pixels.
   */
  private final class Shot extends JComponent {
    private static final int ARROW = 11;
    private static final int PIXELS = 400;
    private final List<Picture> frames;
    private final boolean alwaysArrows;
    private boolean under;
    private int at;

    Shot(List<Picture> frames, int wide, Consumer<Image> look) {
      this.frames = frames;
      this.alwaysArrows = look != null;
      setPreferredSize(new Dimension(wide, wide * 3 / 4));
      if (look != null) {
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        setToolTipText("Click to look closer");
      }
      MouseAdapter clicks = new MouseAdapter() {
        public void mouseClicked(MouseEvent click) {
          int side = ARROW * 3;
          if (frames.size() > 1 && click.getX() < side) step(-1);
          else if (frames.size() > 1 && click.getX() > getWidth() - side) step(1);
          else if (look != null && !frames.isEmpty() && ready(frames.get(at)) != null) look.accept(made(ready(frames.get(at))));
          else if (look == null) handOn(click);
        }

        public void mousePressed(MouseEvent press) {
          if (look == null) handOn(press);
        }

        public void mouseReleased(MouseEvent release) {
          if (look == null) handOn(release);
        }

        public void mouseDragged(MouseEvent drag) {
          if (look == null) handOn(drag);
        }

        public void mouseEntered(MouseEvent entered) {
          under = true;
          repaint();
        }

        public void mouseExited(MouseEvent exited) {
          under = false;
          repaint();
        }
      };
      addMouseListener(clicks);
      addMouseMotionListener(clicks);
    }

    private void handOn(MouseEvent event) {
      getParent().dispatchEvent(SwingUtilities.convertMouseEvent(this, event, getParent()));
    }

    private void step(int by) {
      at = (at + by + frames.size()) % frames.size();
      repaint();
    }

    protected void paintComponent(Graphics pen) {
      Graphics2D g = smooth(pen);
      g.clip(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
      g.setColor(mix(ground, ink, 0.07f));
      g.fillRect(0, 0, getWidth(), getHeight());
      Picture shown = frames.isEmpty() ? null : ready(frames.get(at));
      Image image = shown == null ? null : made(shown);
      if (image != null) {
        double scale = Math.min((double) getWidth() / image.getWidth(null), (double) getHeight() / image.getHeight(null));
        boolean pixels = image.getWidth(null) < PIXELS;
        // A window shrunk to fit would be words too small to read: it is shown as it is, from its corner, or whole.
        if (pixels) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        else scale = shown.window() ? 1 : Math.min(1.0, scale);
        int w = (int) (image.getWidth(null) * scale);
        int h = (int) (image.getHeight(null) * scale);
        g.drawImage(pixels || scale >= 1 ? image : fitted(image, w, h), Math.max(0, (getWidth() - w) / 2),
            Math.max(0, (getHeight() - h) / 2), w, h, null);
      }
      if (frames.size() > 1 && (alwaysArrows || under)) {
        arrow(g, ARROW + 6, false);
        arrow(g, getWidth() - ARROW - 6, true);
      }
      if (frames.size() > 1) {
        int dot = 6, gap = 5, from = (getWidth() - frames.size() * (dot + gap) + gap) / 2;
        for (int i = 0; i < frames.size(); i++) {
          g.setColor(i == at ? accent : new Color(surface.getRed(), surface.getGreen(), surface.getBlue(), 170));
          g.fillOval(from + i * (dot + gap), getHeight() - dot - 7, dot, dot);
        }
      }
      g.dispose();
    }

    private final Map<Image, BufferedImage> fitted = new java.util.WeakHashMap<>();

    /** That picture made smaller, by halves, so that its lines and its words stay smooth instead of breaking up. */
    private BufferedImage fitted(Image image, int w, int h) {
      BufferedImage done = fitted.get(image);
      if (done != null && done.getWidth() == w && done.getHeight() == h) return done;
      done = drawnAt(image, image.getWidth(null), image.getHeight(null));
      while (done.getWidth() / 2 >= w && done.getHeight() / 2 >= h) done = drawnAt(done, done.getWidth() / 2, done.getHeight() / 2);
      done = drawnAt(done, Math.max(1, w), Math.max(1, h));
      fitted.put(image, done);
      return done;
    }

    private static BufferedImage drawnAt(Image image, int w, int h) {
      BufferedImage made = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D pen = made.createGraphics();
      pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      pen.drawImage(image, 0, 0, w, h, null);
      pen.dispose();
      return made;
    }

    private void arrow(Graphics2D g, int x, boolean right) {
      int y = getHeight() / 2;
      g.setColor(new Color(ink.getRed(), ink.getGreen(), ink.getBlue(), 150));
      g.fillOval(x - ARROW, y - ARROW, 2 * ARROW, 2 * ARROW);
      g.setColor(surface);
      g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      int d = right ? 1 : -1;
      g.drawPolyline(new int[] {x - 3 * d, x + 3 * d, x - 3 * d}, new int[] {y - 6, y, y + 6}, 3);
    }
  }
}

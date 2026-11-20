package dev.plugdesk.standard.suggestions;

import dev.plugdesk.desk.Action;
import dev.plugdesk.desk.DeskConfiguration;
import dev.plugdesk.desk.KnowsAbout;
import dev.plugdesk.desk.Window;
import dev.plugdesk.desk.Workbench;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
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
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Everything on the desk that says what it is, on shelves: the menu each is in. Each card has a picture, what it opens
 * drawn as it opens, and a line of what it is; choosing it does it, bringing its plugin first when it is not here.
 * Above the shelves, what was chosen lately. Its colours are the look's.
 */
public final class Catalogue extends JPanel {

  static final String YOURS = "Yours";
  static final String EVERYTHING = "Everything";
  private static final int CARD = 210;
  private static final int GAP = 14;
  private static final int ASIDE = 280;

  private final Color ink = colour("Label.foreground", Color.DARK_GRAY);
  private final Color ground = colour("Panel.background", Color.LIGHT_GRAY);
  private final Color surface = colour("TextField.background", Color.WHITE);
  private final Color accent = colour("List.selectionBackground", Color.BLUE);
  private final Color onAccent = colour("List.selectionForeground", Color.WHITE);
  private final Color soft = mix(ink, ground, 0.45f);
  private final Color line = mix(ink, ground, 0.8f);
  private final Font base = UIManager.getFont("Label.font");

  private final Workbench desk;
  private final List<Action> all;
  private final Map<String, List<Action>> onShelves;
  private final Map<Action, Image> drawn = new HashMap<>();
  private final Map<String, KnowsAbout.About> told = new HashMap<>();
  private final JTextField asked = new JTextField();
  private final JPanel rail = new JPanel(new GridBagLayout());
  private final JLabel heading = words("", 4f, Font.BOLD, ink);
  private final JLabel hint = words("", -1f, Font.PLAIN, soft);
  private final JPanel cards = new JPanel(new GridLayout(0, 3, GAP, GAP));
  private final JPanel picked = new JPanel(new GridBagLayout());
  private final JScrollPane scrolled = new JScrollPane(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
      JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
  private String shelf;
  private Action chosen;
  private int columns = 3;
  private int wide = CARD;

  /** The window it is, under that path. */
  public static Window opening(Workbench desk, String path) {
    return new Window() {
      public String path() {
        return path;
      }

      public JComponent open() {
        return new Catalogue(desk);
      }
    };
  }

  Catalogue(Workbench desk) {
    super(new BorderLayout());
    this.desk = desk;
    this.all = desk.offered().stream().filter(action -> action.description() != null || action.preview() != null)
        .collect(Collectors.toMap(Action::text, action -> action, (first, again) -> first, LinkedHashMap::new))
        .values().stream().toList();
    this.onShelves = all.stream().collect(Collectors.groupingBy(Catalogue::shelfOf, TreeMap::new, Collectors.toList()));
    setBackground(ground);
    setPreferredSize(new Dimension(1150, 700));
    add(header(), BorderLayout.NORTH);
    add(left(), BorderLayout.WEST);
    add(middle(), BorderLayout.CENTER);
    add(aside(), BorderLayout.EAST);
    asked.getDocument().addDocumentListener(new DocumentListener() {
      public void insertUpdate(DocumentEvent e) { showShelf(); }
      public void removeUpdate(DocumentEvent e) { showShelf(); }
      public void changedUpdate(DocumentEvent e) { showShelf(); }
    });
    shelf(on(YOURS).isEmpty() ? EVERYTHING : YOURS);
  }

  /** The cards it shows now, by name, for whoever wants to see what typing or a shelf left. */
  List<String> shown() {
    return java.util.Arrays.stream(cards.getComponents()).map(Component::getName).toList();
  }

  void type(String words) {
    asked.setText(words);
  }

  void shelf(String shelf) {
    this.shelf = shelf;
    showShelf();
  }

  /** The menu it is in, by its last name: the shelf. */
  static String shelfOf(Action action) {
    String menu = action.path().substring(0, action.path().lastIndexOf('/'));
    return menu.substring(menu.lastIndexOf('/') + 1);
  }

  private JComponent header() {
    asked.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
    asked.setBackground(surface);
    asked.setFont(base.deriveFont(base.getSize2D() + 1));
    Plate field = new Plate(surface, soft, 6, 1);
    field.setLayout(new BorderLayout());
    field.setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));
    field.add(asked);
    field.setPreferredSize(new Dimension(0, 40));
    JPanel header = new JPanel(new BorderLayout(24, 0));
    header.setOpaque(false);
    header.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, line),
        BorderFactory.createEmptyBorder(16, 20, 16, 20)));
    JPanel named = stack(2, words("Catalogue", 8f, Font.BOLD, ink),
        words("Everything that goes on the desk: " + all.size() + " things on " + onShelves.size() + " shelves", -1f,
            Font.PLAIN, soft));
    named.setPreferredSize(new Dimension(420, named.getPreferredSize().height));
    header.add(named, BorderLayout.WEST);
    header.add(stack(4, words("Find by name, by what it does or by its shelf", -2f, Font.PLAIN, soft), field),
        BorderLayout.CENTER);
    return header;
  }

  private JComponent left() {
    rail.setOpaque(false);
    JPanel left = new JPanel(new BorderLayout());
    left.setOpaque(false);
    left.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 4));
    left.setPreferredSize(new Dimension(250, 0));
    left.add(rail, BorderLayout.NORTH);
    return left;
  }

  private JComponent middle() {
    JPanel middle = new JPanel(new BorderLayout());
    middle.setOpaque(false);
    JPanel titled = stack(2, heading, hint);
    titled.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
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
    scrolled.getViewport().addComponentListener(new ComponentAdapter() {
      public void componentResized(ComponentEvent resized) {
        int room = resized.getComponent().getWidth() - 40;
        int fit = Math.max(1, (room + GAP) / (CARD + GAP));
        int each = (room - GAP * (fit - 1)) / fit;
        if (fit == columns && each == wide) return;
        columns = fit;
        wide = each;
        showShelf();
      }
    });
    middle.add(scrolled, BorderLayout.CENTER);
    return middle;
  }

  private JComponent aside() {
    picked.setOpaque(false);
    picked.setBorder(BorderFactory.createEmptyBorder(16, 20, 24, 20));
    JPanel aside = new JPanel(new BorderLayout());
    aside.setBackground(surface);
    aside.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, line));
    JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    top.add(picked, BorderLayout.NORTH);
    JScrollPane scrolling = new JScrollPane(top, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
        JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    scrolling.setBorder(null);
    scrolling.setOpaque(false);
    scrolling.getViewport().setOpaque(false);
    scrolling.getVerticalScrollBar().setUnitIncrement(24);
    aside.add(scrolling);
    aside.setPreferredSize(new Dimension(ASIDE + 52, 0));
    return aside;
  }

  private List<Action> on(String shelf) {
    if (YOURS.equals(shelf))
      return DeskConfiguration.kept().lately(all).stream().takeWhile(DeskConfiguration.kept()::wasChosen).toList();
    return EVERYTHING.equals(shelf) || shelf == null ? all : onShelves.getOrDefault(shelf, List.of());
  }

  private void showShelf() {
    String words = asked.getText().trim().toLowerCase();
    List<Action> showing = words.isEmpty() ? on(shelf)
        : all.stream().filter(action -> (Palette.said(action) + " " + shelfOf(action)).toLowerCase().contains(words)).toList();
    heading.setText(words.isEmpty() ? shelf : "Found");
    hint.setText(!words.isEmpty() ? showing.size() + " that say “" + words + "”"
        : YOURS.equals(shelf) ? "What you opened last, the last first"
        : showing.size() + (showing.size() == 1 ? " thing" : " things") + ". Choose one to see it; twice to open it.");
    rail();
    if (!showing.contains(chosen)) chosen = showing.isEmpty() ? null : showing.getFirst();
    cards.setLayout(new GridLayout(0, columns, GAP, GAP));
    cards.removeAll();
    showing.forEach(action -> cards.add(card(action)));
    if (showing.isEmpty()) cards.add(words(YOURS.equals(shelf) && words.isEmpty()
        ? "Nothing here yet: what you open, here or from the menus, is kept here." : "Nothing says that.", 0f, Font.PLAIN, soft));
    cards.revalidate();
    cards.repaint();
    SwingUtilities.invokeLater(() -> scrolled.getVerticalScrollBar().setValue(0));
    pick(chosen);
  }

  private void rail() {
    rail.removeAll();
    GridBagConstraints below = below(2);
    rail.add(row(YOURS), below);
    JLabel shelves = words("SHELVES", -2f, Font.BOLD, soft);
    shelves.setBorder(BorderFactory.createEmptyBorder(14, 12, 4, 12));
    rail.add(shelves, below);
    onShelves.keySet().forEach(one -> rail.add(row(one), below));
    rail.add(Box.createVerticalStrut(12), below);
    rail.add(row(EVERYTHING), below);
    rail.revalidate();
    rail.repaint();
  }

  private JComponent row(String name) {
    boolean on = name.equals(shelf) && asked.getText().isBlank();
    Plate row = new Plate(on ? accent : null, null, 6, 0);
    row.setLayout(new BorderLayout(8, 0));
    row.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
    row.setPreferredSize(new Dimension(0, 38));
    row.add(words(name, 0f, on ? Font.BOLD : Font.PLAIN, on ? onAccent : ink), BorderLayout.CENTER);
    row.add(words(String.valueOf(on(name).size()), -1f, Font.PLAIN, on ? onAccent : soft), BorderLayout.EAST);
    listen(row, new MouseAdapter() {
      public void mouseClicked(MouseEvent click) {
        asked.setText("");
        shelf(name);
      }
    });
    return row;
  }

  private JComponent card(Action action) {
    Plate card = new Plate(surface, action == chosen ? accent : line, 8, 2);
    card.setName(action.text());
    card.setLayout(new BorderLayout());
    card.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
    card.add(new Shot(action, wide - 4), BorderLayout.NORTH);
    JPanel told = stack(4, words(action.text(), 1f, Font.BOLD, ink));
    if (action.description() != null) told.add(wrapped(action.description(), wide - 28, -1f, soft), below(4));
    JPanel tags = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
    tags.setOpaque(false);
    tags.add(words(shelfOf(action), -2f, Font.PLAIN, soft));
    if (action.needs() != null) tags.add(chip("Not here yet"));
    if (DeskConfiguration.kept().wasChosen(action)) tags.add(chip("Used lately"));
    told.add(tags, below(0));
    told.setBorder(BorderFactory.createEmptyBorder(10, 10, 12, 10));
    card.add(told, BorderLayout.CENTER);
    listen(card, new MouseAdapter() {
      public void mouseClicked(MouseEvent click) {
        if (click.getClickCount() == 2) desk.choose(action);
        else if (action != chosen) {
          chosen = action;
          showShelf();
        }
      }
    });
    return card;
  }

  private JComponent chip(String said) {
    Plate chip = new Plate(ink, null, 9, 0);
    chip.setLayout(new BorderLayout());
    chip.setBorder(BorderFactory.createEmptyBorder(1, 8, 1, 8));
    chip.add(words(said, -2f, Font.BOLD, surface));
    JPanel spaced = new JPanel(new BorderLayout());
    spaced.setOpaque(false);
    spaced.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
    spaced.add(chip);
    return spaced;
  }

  private void pick(Action action) {
    picked.removeAll();
    if (action != null) {
      KnowsAbout.About about = told(action);
      GridBagConstraints below = below(14);
      picked.add(about != null && about.picture() != null ? new Shot(about.picture(), ASIDE) : new Shot(action, ASIDE), below);
      picked.add(stack(4, words(action.text(), 6f, Font.BOLD, ink),
          words(about == null ? shelfOf(action) : about.then(), -1f, Font.PLAIN, soft)), below);
      if (action.description() != null) picked.add(wrapped(action.description(), ASIDE, 0f, ink), below);
      if (about != null && about.said() != null)
        picked.add(wrapped("\u201c" + about.said() + "\u201d", ASIDE, -1f, soft), below);
      JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
      buttons.setOpaque(false);
      buttons.add(primary(action.needs() == null ? "Open" : "Bring it and open", () -> desk.choose(action)));
      picked.add(buttons, below);
      if (DeskConfiguration.kept().wasChosen(action))
        picked.add(words("You opened it lately: it is on Yours.", -1f, Font.PLAIN, soft), below);
      JPanel facts = new JPanel(new GridBagLayout());
      facts.setOpaque(false);
      facts.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, line),
          BorderFactory.createEmptyBorder(12, 0, 0, 0)));
      fact(facts, "Shelf", shelfOf(action));
      fact(facts, "In the menus", action.path().replace("/", "  ›  ").replace('∕', '/'));
      if (action.needs() != null) fact(facts, "Comes in", action.needs());
      if (about != null) about.facts().forEach((what, is) -> fact(facts, what, is));
      picked.add(facts, below);
      if (about != null && about.link() != null) picked.add(link("Read about the real one on " + about.where(), about.link()), below);
    }
    picked.revalidate();
    picked.repaint();
  }

  /**
   * What the catalogues outside know of it, once one has answered; until then nothing, and the asking goes on away from
   * the window, which is shown again with the answer if it is still the one chosen.
   */
  private KnowsAbout.About told(Action action) {
    String known = action.known();
    if (known == null || told.containsKey(known)) return known == null ? null : told.get(known);
    told.put(known, null);
    new javax.swing.SwingWorker<KnowsAbout.About, Void>() {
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
        if (action == chosen) pick(action);
      }
    }.execute();
    return null;
  }

  private JComponent link(String said, String to) {
    JLabel link = words("<html><u>" + said + "</u></html>", -1f, Font.BOLD, accent);
    link.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
    link.addMouseListener(new MouseAdapter() {
      public void mouseClicked(MouseEvent click) {
        try {
          java.awt.Desktop.getDesktop().browse(java.net.URI.create(to));
        } catch (Exception noBrowser) {
          link.setToolTipText(to);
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
    facts.add(wrapped(is, ASIDE - 96, -1f, ink), new GridBagConstraints(1, GridBagConstraints.RELATIVE, 1, 1, 1, 0,
        GridBagConstraints.NORTHWEST, GridBagConstraints.HORIZONTAL, new Insets(0, 0, 8, 0), 0, 0));
  }

  private JButton primary(String said, Runnable doing) {
    JButton button = new JButton(said) {
      protected void paintComponent(Graphics pen) {
        Graphics2D g = smooth(pen);
        g.setColor(getModel().isRollover() ? mix(accent, ink, 0.2f) : accent);
        g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
        g.dispose();
        super.paintComponent(pen);
      }
    };
    button.setContentAreaFilled(false);
    button.setBorderPainted(false);
    button.setFocusPainted(false);
    button.setOpaque(false);
    button.setRolloverEnabled(true);
    button.setForeground(onAccent);
    button.setFont(base.deriveFont(Font.BOLD));
    button.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
    button.addActionListener(e -> doing.run());
    return button;
  }

  private JLabel words(String said, float bigger, int style, Color colour) {
    JLabel words = new JLabel(said);
    words.setFont(base.deriveFont(style, base.getSize2D() + bigger));
    words.setForeground(colour);
    return words;
  }

  private JTextArea wrapped(String text, int wide, float bigger, Color colour) {
    JTextArea words = new JTextArea(text);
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

  /** A click anywhere on it is a click on it, the words included. */
  private static void listen(Component component, MouseAdapter listener) {
    component.addMouseListener(listener);
    if (component instanceof Container inside) for (Component part : inside.getComponents()) listen(part, listener);
  }

  private static Color colour(String key, Color otherwise) {
    Color colour = UIManager.getColor(key);
    return colour == null ? otherwise : new Color(colour.getRGB());
  }

  private static Color mix(Color one, Color other, float ofOther) {
    return new Color(Math.round(one.getRed() * (1 - ofOther) + other.getRed() * ofOther),
        Math.round(one.getGreen() * (1 - ofOther) + other.getGreen() * ofOther),
        Math.round(one.getBlue() * (1 - ofOther) + other.getBlue() * ofOther));
  }

  private static Graphics2D smooth(Graphics pen) {
    Graphics2D g = (Graphics2D) pen.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    return g;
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

  /** A picture sixteen by nine, fitted inside: what an action opens, drawn the first time it is shown, or a photograph. */
  private final class Shot extends JComponent {
    private final java.util.function.Supplier<Image> image;

    Shot(Action action, int wide) {
      this.image = () -> drawn.get(action);
      setPreferredSize(new Dimension(wide, wide * 9 / 16));
      if (!drawn.containsKey(action)) SwingUtilities.invokeLater(() -> {
        drawn.computeIfAbsent(action, Catalogue::draw);
        repaint();
      });
    }

    Shot(Image photograph, int wide) {
      this.image = () -> photograph;
      setPreferredSize(new Dimension(wide, wide * 9 / 16));
    }

    protected void paintComponent(Graphics pen) {
      Graphics2D g = smooth(pen);
      g.clip(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
      g.setColor(mix(ground, ink, 0.07f));
      g.fillRect(0, 0, getWidth(), getHeight());
      Image image = this.image.get();
      if (image != null) {
        int room = 10;
        double scale = Math.min(1.0, Math.min((getWidth() - 2.0 * room) / image.getWidth(null),
            (getHeight() - 2.0 * room) / image.getHeight(null)));
        int w = (int) (image.getWidth(null) * scale);
        int h = (int) (image.getHeight(null) * scale);
        g.drawImage(image, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
      }
      g.dispose();
    }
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

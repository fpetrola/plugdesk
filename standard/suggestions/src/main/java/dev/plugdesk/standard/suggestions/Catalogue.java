package dev.plugdesk.standard.suggestions;

import dev.plugdesk.desk.Action;
import dev.plugdesk.desk.DeskConfiguration;
import dev.plugdesk.desk.Window;
import dev.plugdesk.desk.Workbench;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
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
 * Above the shelves, what was chosen lately.
 */
public final class Catalogue extends JPanel {

  static final String YOURS = "Yours";
  static final String EVERYTHING = "Everything";
  private static final int WIDE = 176;
  private static final int HIGH = 100;

  private final Workbench desk;
  private final List<Action> all;
  private final Map<String, List<Action>> onShelves;
  private final Map<Action, Image> drawn = new HashMap<>();
  private final JTextField asked = new JTextField();
  private final DefaultListModel<String> shelves = new DefaultListModel<>();
  private final JList<String> shelfList = new JList<>(shelves);
  private final JPanel cards = new JPanel(new GridLayout(0, 3, 10, 10));
  private final JPanel picked = new JPanel(new BorderLayout(0, 8));
  private final JScrollPane scrolled = new JScrollPane(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
      JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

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
    super(new BorderLayout(10, 10));
    this.desk = desk;
    this.all = desk.offered().stream().filter(action -> action.description() != null || action.preview() != null)
        .collect(Collectors.toMap(Action::text, action -> action, (first, again) -> first, LinkedHashMap::new))
        .values().stream().toList();
    this.onShelves = all.stream().collect(Collectors.groupingBy(Catalogue::shelfOf, TreeMap::new, Collectors.toList()));
    setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
    setPreferredSize(new Dimension(1180, 720));
    asked.putClientProperty("JTextField.placeholderText", "Search by name or by what it does");
    add(asked, BorderLayout.NORTH);
    shelves.addElement(YOURS);
    onShelves.keySet().forEach(shelves::addElement);
    shelves.addElement(EVERYTHING);
    shelfList.setCellRenderer(new DefaultListCellRenderer() {
      public Component getListCellRendererComponent(JList<?> list, Object shelf, int at, boolean on, boolean focus) {
        return super.getListCellRendererComponent(list, shelf + "   " + on((String) shelf).size(), at, on, focus);
      }
    });
    add(new JScrollPane(shelfList), BorderLayout.WEST);
    JPanel top = new JPanel(new BorderLayout());
    top.add(cards, BorderLayout.NORTH);
    scrolled.setViewportView(top);
    scrolled.getVerticalScrollBar().setUnitIncrement(24);
    scrolled.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
      public void componentResized(java.awt.event.ComponentEvent resized) {
        cards.setLayout(new GridLayout(0, Math.max(1, resized.getComponent().getWidth() / (WIDE + 22)), 10, 10));
        cards.revalidate();
      }
    });
    add(scrolled, BorderLayout.CENTER);
    picked.setPreferredSize(new Dimension(320, 0));
    add(picked, BorderLayout.EAST);
    shelfList.addListSelectionListener(e -> showShelf());
    asked.getDocument().addDocumentListener(new DocumentListener() {
      public void insertUpdate(DocumentEvent e) { showShelf(); }
      public void removeUpdate(DocumentEvent e) { showShelf(); }
      public void changedUpdate(DocumentEvent e) { showShelf(); }
    });
    shelfList.setSelectedValue(on(YOURS).isEmpty() ? EVERYTHING : YOURS, true);
  }

  /** The cards it shows now, by name, for whoever wants to see what typing or a shelf left. */
  List<String> shown() {
    return java.util.Arrays.stream(cards.getComponents()).map(Component::getName).toList();
  }

  void type(String words) {
    asked.setText(words);
  }

  void shelf(String shelf) {
    shelfList.setSelectedValue(shelf, false);
  }

  /** The menu it is in, by its last name: the shelf. */
  static String shelfOf(Action action) {
    String menu = action.path().substring(0, action.path().lastIndexOf('/'));
    return menu.substring(menu.lastIndexOf('/') + 1);
  }

  private List<Action> on(String shelf) {
    if (YOURS.equals(shelf))
      return DeskConfiguration.kept().lately(all).stream().takeWhile(DeskConfiguration.kept()::wasChosen).toList();
    return EVERYTHING.equals(shelf) || shelf == null ? all : onShelves.getOrDefault(shelf, List.of());
  }

  private void showShelf() {
    String words = asked.getText().trim().toLowerCase();
    List<Action> showing = words.isEmpty() ? on(shelfList.getSelectedValue())
        : all.stream().filter(action -> (Palette.said(action) + " " + shelfOf(action)).toLowerCase().contains(words)).toList();
    cards.removeAll();
    showing.forEach(action -> cards.add(card(action)));
    if (showing.isEmpty()) cards.add(new JLabel(YOURS.equals(shelfList.getSelectedValue()) && words.isEmpty()
        ? "Nothing here yet: what you open, here or from the menus, is kept here." : "Nothing says that."));
    cards.revalidate();
    cards.repaint();
    SwingUtilities.invokeLater(() -> scrolled.getVerticalScrollBar().setValue(0));
    if (!showing.isEmpty()) pick(showing.getFirst());
  }

  private JComponent card(Action action) {
    JLabel picture = picture(action, WIDE, HIGH);
    JPanel words = told(action, WIDE, 0f);
    JPanel card = new JPanel(new BorderLayout(0, 6));
    card.setName(action.text());
    card.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
    card.add(picture, BorderLayout.NORTH);
    card.add(words, BorderLayout.CENTER);
    listen(card, new MouseAdapter() {
      public void mouseClicked(MouseEvent click) {
        if (click.getClickCount() == 2) desk.choose(action);
        else pick(action);
      }
    });
    return card;
  }

  private void pick(Action action) {
    picked.removeAll();
    JPanel words = new JPanel(new BorderLayout(0, 12));
    words.add(told(action, 310, 8f), BorderLayout.NORTH);
    JButton doIt = new JButton(action.needs() == null ? "Open" : "Bring it and open");
    doIt.addActionListener(e -> desk.choose(action));
    JPanel button = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 0, 0));
    button.add(doIt);
    words.add(button, BorderLayout.CENTER);
    JPanel top = new JPanel(new BorderLayout());
    top.add(words, BorderLayout.NORTH);
    picked.add(picture(action, 316, 178), BorderLayout.NORTH);
    picked.add(top, BorderLayout.CENTER);
    picked.revalidate();
    picked.repaint();
  }

  /** Its name, what it is and its shelf, one under the other, wrapped to that width; the name that much bigger. */
  private static JPanel told(Action action, int wide, float bigger) {
    JPanel told = new JPanel(new java.awt.GridBagLayout());
    java.awt.GridBagConstraints below = new java.awt.GridBagConstraints(0, -1, 1, 1, 1, 0,
        java.awt.GridBagConstraints.WEST, java.awt.GridBagConstraints.HORIZONTAL, new java.awt.Insets(0, 0, 3, 0), 0, 0);
    JLabel name = new JLabel(action.text());
    name.setFont(name.getFont().deriveFont(java.awt.Font.BOLD, name.getFont().getSize2D() + bigger));
    told.add(name, below);
    if (action.description() != null) told.add(wrapped(action.description(), wide), below);
    JLabel shelf = new JLabel(shelfOf(action) + (action.needs() == null ? "" : "  ·  comes in " + action.needs()));
    shelf.setForeground(Color.GRAY);
    told.add(shelf, below);
    return told;
  }

  private static javax.swing.JTextArea wrapped(String text, int wide) {
    javax.swing.JTextArea words = new javax.swing.JTextArea(text);
    words.setLineWrap(true);
    words.setWrapStyleWord(true);
    words.setEditable(false);
    words.setFocusable(false);
    words.setOpaque(false);
    words.setFont(new JLabel().getFont());
    words.setSize(wide, Short.MAX_VALUE);
    words.setPreferredSize(new Dimension(wide, words.getPreferredSize().height));
    return words;
  }

  /** Its picture at that size, drawn once and after the window has had its turn to paint. */
  private JLabel picture(Action action, int wide, int high) {
    JLabel picture = new JLabel();
    picture.setPreferredSize(new Dimension(wide, high));
    picture.setHorizontalAlignment(JLabel.CENTER);
    picture.setOpaque(true);
    picture.setBackground(new Color(0, 0, 0, 20));
    SwingUtilities.invokeLater(() -> {
      Image image = drawn.computeIfAbsent(action, Catalogue::draw);
      if (image != null) picture.setIcon(new ImageIcon(fitted(image, wide, high)));
    });
    return picture;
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
      java.awt.Graphics2D pen = image.createGraphics();
      window.paint(pen);
      pen.dispose();
      return image;
    } catch (RuntimeException cannotBeMadeHere) {
      return null;
    }
  }

  /** A click anywhere on it is a click on it, the words included. */
  private static void listen(Component component, MouseAdapter listener) {
    component.addMouseListener(listener);
    if (component instanceof Container inside) for (Component part : inside.getComponents()) listen(part, listener);
  }

  private static void layOut(Component component) {
    component.doLayout();
    if (component instanceof Container inside) for (Component part : inside.getComponents()) layOut(part);
  }

  private static Image fitted(Image image, int wide, int high) {
    double scale = Math.min(1.0, Math.min((double) wide / image.getWidth(null), (double) high / image.getHeight(null)));
    return image.getScaledInstance((int) (image.getWidth(null) * scale), (int) (image.getHeight(null) * scale),
        Image.SCALE_SMOOTH);
  }
}

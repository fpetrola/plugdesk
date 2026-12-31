package dev.plugdesk.desk;

import dev.plugdesk.app.Plugins;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShelvesTest {

  /** A scan thousands of pixels wide is read small: whole, it is hundreds of megabytes no card shows. */
  @Test
  void aHugePictureIsReadSmallAndAnOrdinaryOneAsItIs(@TempDir Path dir) throws Exception {
    Path huge = dir.resolve("box.png"), screen = dir.resolve("screen.png");
    ImageIO.write(new BufferedImage(5000, 300, BufferedImage.TYPE_INT_RGB), "png", huge.toFile());
    ImageIO.write(new BufferedImage(256, 192, BufferedImage.TYPE_INT_RGB), "png", screen.toFile());

    Image small = Shelves.Picture.at(huge.toUri().toString()).made().call();
    Image same = Shelves.Picture.at(screen.toUri().toString()).made().call();

    assertTrue(small.getWidth(null) <= 1600, "read " + small.getWidth(null) + " wide");
    assertEquals(256, same.getWidth(null));
  }

  @Test
  void aGalleryComesBackAsItWasLeftWhereverItIsInItsWindow() throws Exception {
    Shelves<String> left = gallery(1200);
    drag(left, 0, 60);
    drag(left, 1, -50);
    clickOn(left, "Smaller cards, more of them");
    onItsThread(() -> {
      left.shelf("Numbers");
      left.type("1");
    });
    Map<String, String> kept = kept(left);

    Shelves<String> back = gallery(1200);
    giveBack(back, kept);

    assertEquals(310, split(back, 0).getDividerLocation());
    assertEquals(split(left, 1).getDividerLocation(), split(back, 1).getDividerLocation());
    assertEquals(columns(gallery(1200)) + 1, columns(back));
    assertEquals("Numbers", back.shelf());
    assertEquals("1", back.words());
    assertEquals(kept, kept(back));
  }

  @Test
  void whatWasLeftInAWideWindowLeavesRoomForTheCardsInANarrowOne() throws Exception {
    Shelves<String> left = gallery(1400);
    drag(left, 0, 400);
    drag(left, 1, -200);
    Shelves<String> narrow = gallery(800);

    giveBack(narrow, kept(left));

    JSplitPane inner = split(narrow, 1);
    assertTrue(inner.getDividerLocation() >= 200, "the cards have " + inner.getDividerLocation());
    resize(narrow, 1400);
    assertEquals(650, split(narrow, 0).getDividerLocation(), "and with room again, as it was left");
  }

  /** One that comes back with the desk is made before the look it is seen in. */
  @Test
  void aLookPutOnLaterIsTheOneItIsPaintedIn() throws Exception {
    Shelves<String> shelves = gallery(1200);
    UIManager.put("Panel.background", Color.MAGENTA);
    try {
      BufferedImage painted = new BufferedImage(1200, 600, BufferedImage.TYPE_INT_RGB);
      onItsThread(() -> shelves.paint(painted.getGraphics()));
      assertEquals(Color.MAGENTA, new Color(painted.getRGB(1, 1)));
    } finally {
      UIManager.put("Panel.background", null);
    }
  }

  @Test
  void aDividerNobodyMovedIsNotKept() throws Exception {
    Shelves<String> shelves = gallery(1200);
    resize(shelves, 353);

    assertEquals(Set.of("shelves.card", "shelves.shelf", "shelves.words"), kept(shelves).keySet());
  }

  @Test
  void aShelfThatIsNoMoreIsNotGoneBackTo() throws Exception {
    Shelves<String> shelves = gallery(1200);

    giveBack(shelves, Map.of("shelves.shelf", "Gone", "shelves.words", ""));

    assertEquals("All", shelves.shelf());
  }

  @Test
  void aShelfStillBeingLookedForWhenItComesBackIsGoneBackTo() throws Exception {
    onItsThread(() -> {
      Shelves<String> shelves = new Shelves<>(new Numbers() {
        public boolean far() {
          return true;
        }
      }, "All", (name, looked) -> { });
      new Shelves.Left().bringBack(shelves, Map.of("shelves.shelf", "Numbers"));
      assertEquals("Numbers", shelves.shelf());
    });
  }

  /** What a far catalogue found joining what was here already must not move the page from under who is reading it. */
  @Test
  void whatItsOwnerLearntLaterIsLaidOutWhereItWas() throws Exception {
    Shelves<String> shelves = gallery(1200);
    JScrollBar bar = scrolled(shelves).getVerticalScrollBar();
    onItsThread(() -> bar.setValue(bar.getMaximum()));
    lay(shelves);
    int read = shelves.shown().size();
    onItsThread(() -> bar.setValue(900));
    clickOn(shelves, named(shelves, "7"));

    onItsThread(() -> shelves.now(IntStream.range(0, 300).mapToObj(String::valueOf).toList()));
    lay(shelves);

    assertTrue(read > 60, "read as far as " + read);
    assertEquals(read, shelves.shown().size());
    assertEquals(900, bar.getValue());
    assertEquals("7", ((JLabel) named(split(shelves, 1).getRightComponent(), "7", JLabel.class)).getText());
    assertTrue(says(shelves, "300 found"));
  }

  @Test
  void morePagesComingWhenItsOwnerSaysWhatThereIsAreNotAddedToIt() throws Exception {
    List<CountDownLatch> asked = List.of(new CountDownLatch(1), new CountDownLatch(1)), answered = List.of(new CountDownLatch(1), new CountDownLatch(1));
    Iterator<Integer> pages = List.of(0, 1).iterator();
    Shelves<String> shelves = gallery(1200, new Numbers() {
      public Supplier<List<String>> on(String shelf, String words) {
        return () -> numbers(0, 40);
      }

      public Supplier<List<String>> more(String shelf, String words, List<String> shown) {
        if (!pages.hasNext()) return null;
        int page = pages.next();
        return () -> {
          asked.get(page).countDown();
          waitFor(answered.get(page));
          return numbers(shown.size(), shown.size() + 3);
        };
      }
    });
    toTheEnd(shelves);
    waitFor(asked.get(0));
    onItsThread(() -> shelves.now(numbers(0, 43)));
    toTheEnd(shelves);
    waitFor(asked.get(1));

    answered.get(0).countDown();
    Thread.sleep(300);
    lay(shelves);
    assertEquals(numbers(0, 43), shelves.shown());

    answered.get(1).countDown();
    Thread.sleep(300);
    lay(shelves);
    assertEquals(numbers(0, 46), shelves.shown());
  }

  /** With too few to scroll there would be no reaching the rest. */
  @Test
  void moreIsBroughtWhileTheCardsLeaveRoomForItAndNoFurther() throws Exception {
    AtomicInteger asked = new AtomicInteger();
    Shelves<String> shelves = gallery(1200, new Numbers() {
      public Supplier<List<String>> on(String shelf, String words) {
        return List::of;
      }

      public Supplier<List<String>> more(String shelf, String words, List<String> shown) {
        asked.incrementAndGet();
        return () -> numbers(shown.size(), shown.size() + 2);
      }
    });
    quiet(shelves);

    JScrollBar bar = scrolled(shelves).getVerticalScrollBar();
    assertTrue(bar.getMaximum() > bar.getVisibleAmount(), "nothing to scroll with " + shelves.shown());
    assertEquals(numbers(0, asked.get() * 2), shelves.shown());
    assertTrue(asked.get() < 10, asked + " times");
  }

  @Test
  void whenNothingMoreComesItIsNotAskedForAgain() throws Exception {
    AtomicInteger asked = new AtomicInteger();
    Shelves<String> shelves = gallery(1200, new Numbers() {
      public Supplier<List<String>> on(String shelf, String words) {
        return () -> numbers(0, 2);
      }

      public Supplier<List<String>> more(String shelf, String words, List<String> shown) {
        return () -> {
          asked.incrementAndGet();
          return List.of();
        };
      }
    });
    quiet(shelves);

    assertEquals(numbers(0, 2), shelves.shown());
    assertEquals(1, asked.get());
  }

  @Test
  void itsOwnerIsToldWhichAreGoingToBeSeenBeforeTheirCardsAreAskedFor() throws Exception {
    Set<String> told = ConcurrentHashMap.newKeySet();
    List<Boolean> onTheWindows = new CopyOnWriteArrayList<>();
    Shelves<String> shelves = gallery(1200, new Numbers() {
      public boolean far() {
        return true;
      }

      public Supplier<List<String>> on(String shelf, String words) {
        return words.isEmpty() ? () -> numbers(0, 120) : () -> numbers(1000, 1200);
      }

      public Supplier<List<String>> more(String shelf, String words, List<String> shown) {
        return shown.size() < 200 ? () -> numbers(shown.size(), shown.size() + 50) : null;
      }

      public void aboutToShow(List<String> things) {
        onTheWindows.add(SwingUtilities.isEventDispatchThread());
        told.addAll(things);
      }

      public Shelves.Card card(String thing) {
        assertTrue(told.contains(thing), thing);
        return super.card(thing);
      }
    });
    quiet(shelves);

    assertEquals(Set.copyOf(numbers(0, 60)), told);
    for (int shown : new int[]{120, 170}) {
      toTheEnd(shelves);
      quiet(shelves);
      assertEquals(numbers(0, shown), shelves.shown());
    }
    onItsThread(() -> shelves.now(numbers(500, 700)));
    quiet(shelves);
    assertEquals(numbers(500, 670), shelves.shown());

    onItsThread(() -> shelves.type("another search, without the one chosen"));
    quiet(shelves);
    assertEquals(numbers(1000, 1060), shelves.shown());
    assertFalse(told.contains("1060"), "asked of one not seen");
    assertFalse(onTheWindows.contains(true), "asked in the window's way");
  }

  /** What is being got ready when its owner says what there is is of the same things: neither cut short nor at once. */
  @Test
  void oneGettingReadyIsLeftToEndAndWhatItWasForIsDropped() throws Exception {
    CountDownLatch begun = new CountDownLatch(1), go = new CountDownLatch(1);
    AtomicInteger atOnce = new AtomicInteger();
    List<String> wrong = new CopyOnWriteArrayList<>();
    Shelves<String> shelves = gallery(1200, new Numbers() {
      public boolean far() {
        return true;
      }

      public void aboutToShow(List<String> things) {
        if (atOnce.incrementAndGet() > 1) wrong.add("two at once");
        begun.countDown();
        try {
          if (!go.await(5, TimeUnit.SECONDS)) wrong.add("kept waiting");
        } catch (InterruptedException cut) {
          wrong.add("cut short");
        }
        atOnce.decrementAndGet();
      }
    });
    waitFor(begun);
    onItsThread(() -> shelves.now(numbers(500, 520)));
    quiet(shelves);
    assertEquals(List.of(), shelves.shown());

    go.countDown();
    quiet(shelves);

    assertEquals(numbers(500, 520), shelves.shown());
    assertEquals(List.of(), wrong);
  }

  @Test
  void whatIsComingWhenSomethingElseIsLookedForIsNotAddedToWhatWasThere() throws Exception {
    CountDownLatch bringing = new CountDownLatch(1), brought = new CountDownLatch(1), found = new CountDownLatch(1);
    Shelves<String> shelves = gallery(1200, new Numbers() {
      private boolean filtered;

      public boolean far() {
        return true;
      }

      public Supplier<List<String>> on(String shelf, String words) {
        boolean first = !filtered;
        filtered = true;
        return () -> {
          if (!first) waitFor(found);
          return first ? numbers(0, 40) : numbers(100, 140);
        };
      }

      public Supplier<List<String>> more(String shelf, String words, List<String> shown) {
        return () -> {
          bringing.countDown();
          while (brought.getCount() > 0) Thread.onSpinWait();
          return numbers(40, 43);
        };
      }
    });
    quiet(shelves);
    toTheEnd(shelves);
    waitFor(bringing);

    onItsThread(shelves::again);
    brought.countDown();
    quiet(shelves);
    assertEquals(numbers(0, 40), shelves.shown());

    found.countDown();
    quiet(shelves);
    assertEquals(numbers(100, 140), shelves.shown());
  }

  /** What is found again are other objects that say the same, as after keeping a favourite. */
  @Test
  void theSameSearchAskedAgainStaysWhereItWasAndAnotherBeginsFromTheTop() throws Exception {
    Shelves<String> shelves = gallery(1200, new Numbers() {
      private int asked;

      public Supplier<List<String>> on(String shelf, String words) {
        String time = "#" + asked++;
        return () -> numbers(words.isEmpty() ? 0 : 7, 200).stream().map(one -> one + time).toList();
      }

      public Shelves.Card card(String thing) {
        return super.card(thing.replaceFirst("#.*", ""));
      }
    });
    toTheEnd(shelves);
    quiet(shelves);
    assertEquals(120, shelves.shown().size());
    clickOn(shelves, named(shelves, "90"));
    JScrollBar bar = scrolled(shelves).getVerticalScrollBar();
    onItsThread(() -> bar.setValue(900));

    onItsThread(shelves::again);
    quiet(shelves);

    assertEquals(900, bar.getValue());
    assertEquals(120, shelves.shown().size());
    assertEquals("90", ((JLabel) named(split(shelves, 1).getRightComponent(), "90", JLabel.class)).getText());

    onItsThread(() -> shelves.type("7"));
    quiet(shelves);
    assertEquals(0, bar.getValue());
    assertEquals(60, shelves.shown().size());
  }

  @Test
  void whatWasKeptThatIsNoNumberIsAsIfItWereNotAndTheRestComesBack() throws Exception {
    Shelves<String> shelves = gallery(1200);

    giveBack(shelves, Map.of("shelves.shelf", "Numbers", "shelves.words", "1", "shelves.card", "big",
        "shelves.rail", "", "shelves.aside", "260"));

    assertEquals("Numbers", shelves.shelf());
    assertEquals("1", shelves.words());
    assertEquals(kept(gallery(1200)).get("shelves.card"), kept(shelves).get("shelves.card"));
    assertEquals("260", kept(shelves).get("shelves.aside"));
  }

  @Test
  void aCardDraggedCarriesWhatItsOwnerSaysFromAnyPartOfItAndIsNotChosenNorOpened() throws Exception {
    for (int width : new int[]{1200, 500}) {
      for (boolean byThePicture : new boolean[]{false, true}) {
        Carrying owner = new Carrying("seven");
        Shelves<String> shelves = gallery(width, owner);
        JComponent card = named(shelves, "7");
        Component part = byThePicture ? picture(card) : named(card, "7", JLabel.class);
        assertEquals(0, owner.asked.get(), "asked when laid out");

        mouse(part, MouseEvent.MOUSE_PRESSED, 3);
        mouse(part, MouseEvent.MOUSE_DRAGGED, 4);
        assertEquals(0, owner.asked.get(), "a shaky click is no drag");
        mouse(part, MouseEvent.MOUSE_DRAGGED, 40);
        mouse(part, MouseEvent.MOUSE_DRAGGED, 60);
        mouse(part, MouseEvent.MOUSE_RELEASED, 60);
        mouse(part, MouseEvent.MOUSE_CLICKED, 60);

        assertEquals(1, owner.asked.get());
        Clipboard taken = new Clipboard("taken");
        card.getTransferHandler().exportToClipboard(card, taken, TransferHandler.COPY);
        assertEquals(Optional.of("seven"), Carried.as(taken.getContents(null), String.class));
        assertTrue(card.getTransferHandler().getDragImage() != null, "nothing under the pointer");
        assertEquals(null, card.getDropTarget(), "what is dropped on a card is for what holds the gallery");
        assertEquals("0", chosen(shelves));
        assertEquals(List.of(), owner.opened);
      }
    }
  }

  @Test
  void aCardWithNothingToCarryIsClickedAsBefore() throws Exception {
    Carrying owner = new Carrying(null);
    Shelves<String> shelves = gallery(1200, owner);
    Component picture = picture(named(shelves, "7"));

    mouse(picture, MouseEvent.MOUSE_PRESSED, 30);
    mouse(picture, MouseEvent.MOUSE_DRAGGED, 90);
    mouse(picture, MouseEvent.MOUSE_DRAGGED, 100);
    mouse(picture, MouseEvent.MOUSE_CLICKED, 100);
    lay(shelves);

    assertEquals(1, owner.asked.get());
    assertEquals(null, ((JComponent) picture.getParent()).getTransferHandler());
    assertEquals("7", chosen(shelves));
  }

  @Test
  void onlyTheMainButtonDragsAndAfterADragTheNextClickChooses() throws Exception {
    Carrying owner = new Carrying("seven");
    Shelves<String> shelves = gallery(1200, owner);
    JComponent card = named(shelves, "7");

    mouse(card, MouseEvent.MOUSE_PRESSED, 3, MouseEvent.BUTTON3);
    mouse(card, MouseEvent.MOUSE_DRAGGED, 60, MouseEvent.BUTTON3);
    assertEquals(0, owner.asked.get());

    mouse(card, MouseEvent.MOUSE_PRESSED, 3);
    mouse(card, MouseEvent.MOUSE_DRAGGED, 60);
    mouse(card, MouseEvent.MOUSE_PRESSED, 3);
    mouse(card, MouseEvent.MOUSE_CLICKED, 3);
    lay(shelves);

    assertEquals(1, owner.asked.get());
    assertEquals("7", chosen(shelves));
  }

  private static class Carrying extends Numbers {
    final AtomicInteger asked = new AtomicInteger();
    final List<String> opened = new CopyOnWriteArrayList<>();
    private final Object what;

    Carrying(Object what) {
      this.what = what;
    }

    public Object carried(String thing) {
      assertEquals("7", thing);
      assertTrue(SwingUtilities.isEventDispatchThread());
      asked.incrementAndGet();
      return what;
    }

    public void open(String thing) {
      opened.add(thing);
    }
  }

  private static Component picture(JComponent card) {
    return all(card, JComponent.class).stream().filter(one -> one.getClass().getSimpleName().equals("Shot")).findFirst().orElseThrow();
  }

  /** Told by the one on the right, which a narrow gallery gives up: widened to be read. */
  private static String chosen(Shelves<?> shelves) throws Exception {
    resize(shelves, 1200);
    return all(split(shelves, 1).getRightComponent(), JLabel.class).getFirst().getText();
  }

  /** What is brought away from the window comes, is laid out and maybe asks for more. */
  private static void quiet(Shelves<?> shelves) throws Exception {
    for (int i = 0; i < 20; i++) {
      Thread.sleep(50);
      lay(shelves);
    }
  }

  private static void toTheEnd(Shelves<?> shelves) throws Exception {
    JScrollBar bar = scrolled(shelves).getVerticalScrollBar();
    onItsThread(() -> {
      bar.setValue(0);
      bar.setValue(bar.getMaximum());
    });
  }

  private static List<String> numbers(int from, int to) {
    return IntStream.range(from, to).mapToObj(String::valueOf).toList();
  }

  private static void waitFor(CountDownLatch latch) {
    try {
      assertTrue(latch.await(10, TimeUnit.SECONDS));
    } catch (InterruptedException stopped) {
      throw new IllegalStateException(stopped);
    }
  }

  private static class Numbers implements Shelves.Of<String> {
    public String title() { return "Numbers"; }
    public String subtitle() { return ""; }
    public String finding() { return "Find"; }
    public List<Shelves.Shelf> shelves() { return List.of(new Shelves.Shelf(null, "All", -1), new Shelves.Shelf(null, "Numbers", -1)); }
    public Supplier<List<String>> on(String shelf, String words) {
      return () -> IntStream.range(0, 200).mapToObj(String::valueOf).filter(one -> one.contains(words)).toList();
    }
    public String hint(String shelf, String words, int found) { return found + " found"; }
    public String nothing(String shelf, String words) { return "Nothing"; }
    public Shelves.Card card(String thing) { return new Shelves.Card(thing, null, null, List.of()); }
    public List<Shelves.Picture> pictures(String thing, KnowsAbout.About about) { return List.of(); }
    public Shelves.Detail detail(String thing, KnowsAbout.About about) { return new Shelves.Detail(null, null, List.of(), null, Map.of()); }
    public String known(String thing) { return null; }
    public void open(String thing) { }
  }

  /** On a panel, as a window that has more than its gallery holds it. */
  private static Shelves<String> gallery(int width) throws Exception {
    return gallery(width, new Numbers());
  }

  private static Shelves<String> gallery(int width, Numbers numbers) throws Exception {
    List<Shelves<String>> made = new ArrayList<>();
    onItsThread(() -> {
      made.add(new Shelves<>(numbers, "All", (name, looked) -> { }));
      new JPanel(new BorderLayout()).add(made.getFirst());
    });
    resize(made.getFirst(), width);
    return made.getFirst();
  }

  private static Map<String, String> kept(Shelves<?> shelves) {
    Map<String, String> kept = new TreeMap<>();
    Plugins.found(WindowInside.class).forEach(inside -> inside.keep((JComponent) shelves.getParent(), kept));
    return kept;
  }

  private static void giveBack(Shelves<?> shelves, Map<String, String> kept) throws Exception {
    onItsThread(() -> Plugins.found(WindowInside.class).forEach(inside -> inside.bringBack((JComponent) shelves.getParent(), kept)));
    lay(shelves);
  }

  private static void resize(Shelves<?> shelves, int width) throws Exception {
    onItsThread(() -> shelves.setSize(width, 700));
    lay(shelves);
  }

  /** Laid out without a screen, until what being resized tells its parts has settled. */
  private static void lay(Container shelves) throws Exception {
    for (int i = 0; i < 4; i++) onItsThread(() -> layOut(shelves));
  }

  private static void layOut(Container container) {
    container.doLayout();
    for (Component inside : container.getComponents()) if (inside instanceof Container within) layOut(within);
  }

  private static void onItsThread(Runnable doing) throws Exception {
    SwingUtilities.invokeAndWait(doing);
  }

  private static JSplitPane split(Shelves<?> shelves, int at) {
    return all(shelves, JSplitPane.class).get(at);
  }

  private static JScrollPane scrolled(Shelves<?> shelves) {
    return all(split(shelves, 1).getLeftComponent(), JScrollPane.class).getFirst();
  }

  private static int columns(Shelves<?> shelves) {
    return ((GridLayout) named(shelves, "10").getParent().getLayout()).getColumns();
  }

  private static JComponent named(Component in, String name) {
    return named(in, name, JComponent.class);
  }

  private static JComponent named(Component in, String name, Class<? extends JComponent> type) {
    return all(in, type).stream().filter(one -> name.equals(one instanceof JLabel said ? said.getText() : one.getName())).findFirst().orElseThrow();
  }

  private static boolean says(Component in, String text) {
    return all(in, JLabel.class).stream().anyMatch(said -> text.equals(said.getText()));
  }

  private static <C> List<C> all(Component in, Class<C> type) {
    List<C> found = new ArrayList<>();
    if (type.isInstance(in)) found.add(type.cast(in));
    if (in instanceof Container container) for (Component one : container.getComponents()) found.addAll(all(one, type));
    return found;
  }

  private static void drag(Shelves<?> shelves, int at, int by) throws Exception {
    Component divider = ((BasicSplitPaneUI) split(shelves, at).getUI()).getDivider();
    mouse(divider, MouseEvent.MOUSE_PRESSED, 3);
    mouse(divider, MouseEvent.MOUSE_DRAGGED, 3 + by);
    lay(shelves);
    mouse(divider, MouseEvent.MOUSE_RELEASED, 3);
    lay(shelves);
  }

  private static void clickOn(Shelves<?> shelves, String tooltip) throws Exception {
    JButton button = all(shelves, JButton.class).stream().filter(one -> tooltip.equals(one.getToolTipText())).findFirst().orElseThrow();
    onItsThread(button::doClick);
    lay(shelves);
  }

  private static void clickOn(Shelves<?> shelves, JComponent card) throws Exception {
    mouse(card, MouseEvent.MOUSE_CLICKED, 3);
    lay(shelves);
  }

  /** Through the queue, as a real one comes. */
  private static void mouse(Component on, int what, int x) throws Exception {
    mouse(on, what, x, MouseEvent.BUTTON1);
  }

  private static void mouse(Component on, int what, int x, int button) throws Exception {
    Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(new MouseEvent(on, what, System.currentTimeMillis(),
        InputEvent.getMaskForButton(button), x, 3, 1, false, button));
    onItsThread(() -> { });
  }
}

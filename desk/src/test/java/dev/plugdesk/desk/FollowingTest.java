package dev.plugdesk.desk;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.datatransfer.StringSelection;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DragGestureEvent;
import java.awt.dnd.DragGestureRecognizer;
import java.awt.dnd.DragSource;
import java.awt.dnd.DragSourceContext;
import java.awt.dnd.DragSourceDragEvent;
import java.awt.dnd.DragSourceDropEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Needs a display: run with {@code -Djava.awt.headless=false}. */
class FollowingTest {
  private final JPanel card = new JPanel();
  private final JButton beneath = new JButton();
  private JFrame left, right;

  @BeforeEach
  void windows() throws Exception {
    assumeFalse(GraphicsEnvironment.isHeadless());
    SwingUtilities.invokeAndWait(() -> {
      left = window(100);
      left.add(beneath);
      left.setVisible(true);
      right = window(500);
      right.setVisible(true);
    });
  }

  @AfterEach
  void close() throws Exception {
    if (left == null) return;
    SwingUtilities.invokeAndWait(() -> {
      left.dispose();
      right.dispose();
    });
  }

  @Test
  void thePictureGoesBelowRightOfThePointerInTheWindowUnderItAndNowhereOverNone() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Following following = new Following(card, new BufferedImage(60, 40, BufferedImage.TYPE_INT_ARGB));
      DragSourceContext drag = dragOf(card);

      moved(following, drag, left, 50, 60);
      assertEquals(new Rectangle(62, 72, 60, 40), shown(left).getFirst().getBounds());
      moved(following, drag, left, 80, 90);
      assertEquals(new Rectangle(92, 102, 60, 40), shown(left).getFirst().getBounds());

      moved(following, drag, right, 10, 10);
      assertEquals(List.of(), shown(left));
      assertEquals(1, shown(right).size());

      moved(following, drag, right, 10, 500);
      assertEquals(List.of(), shown(right));
      following.dragDropEnd(new DragSourceDropEvent(drag));
    });
  }

  @Test
  void itIsNeverWhatIsUnderThePointer() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Following following = new Following(card, new BufferedImage(60, 40, BufferedImage.TYPE_INT_ARGB));
      DragSourceContext drag = dragOf(card);
      moved(following, drag, left, 50, 60);

      Component picture = shown(left).getFirst();
      assertFalse(picture.contains(5, 5));
      assertSame(beneath, SwingUtilities.getDeepestComponentAt(left.getLayeredPane(), picture.getX() + 5, picture.getY() + 5));
      following.dragDropEnd(new DragSourceDropEvent(drag));
    });
  }

  @Test
  void whenTheDragEndsNothingIsLeft() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      DragSource source = DragSource.getDefaultDragSource();
      Object[] listening = source.getDragSourceListeners(), moving = source.getDragSourceMotionListeners();
      for (boolean another : new boolean[]{false, true}) {
        Following following = new Following(card, new BufferedImage(60, 40, BufferedImage.TYPE_INT_ARGB));
        DragSourceContext drag = dragOf(card);
        moved(following, drag, left, 50, 60);

        // A drag that never started says no end: the next one, of something else, takes it away.
        if (another) moved(following, dragOf(beneath), left, 60, 60);
        else following.dragDropEnd(new DragSourceDropEvent(drag));

        assertEquals(List.of(), shown(left));
        assertArrayEquals(listening, source.getDragSourceListeners());
        assertArrayEquals(moving, source.getDragSourceMotionListeners());
      }
    });
  }

  private static JFrame window(int x) {
    JFrame window = new JFrame();
    window.setUndecorated(true);
    window.setBounds(x, 100, 300, 300);
    return window;
  }

  private static List<Component> shown(JFrame in) {
    return List.of(in.getLayeredPane().getComponentsInLayer(JLayeredPane.DRAG_LAYER));
  }

  private static void moved(Following following, DragSourceContext drag, JFrame over, int x, int y) {
    Point at = new Point(x, y);
    SwingUtilities.convertPointToScreen(at, over.getLayeredPane());
    following.dragMouseMoved(new DragSourceDragEvent(drag, DnDConstants.ACTION_COPY, DnDConstants.ACTION_COPY, 0, at.x, at.y));
  }

  private static DragSourceContext dragOf(Component from) {
    DragGestureRecognizer gestures = new DragGestureRecognizer(DragSource.getDefaultDragSource(), from, DnDConstants.ACTION_COPY) {
      protected void registerListeners() {
      }

      protected void unregisterListeners() {
      }
    };
    DragGestureEvent start = new DragGestureEvent(gestures, DnDConstants.ACTION_COPY, new Point(),
        List.of(new MouseEvent(from, MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, 1, false)));
    return new DragSourceContext(start, null, null, null, new StringSelection(""), null);
  }
}

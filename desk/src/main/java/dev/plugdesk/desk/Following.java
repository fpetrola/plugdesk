package dev.plugdesk.desk;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.RootPaneContainer;
import java.awt.AlphaComposite;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Point;
import java.awt.Window;
import java.awt.dnd.DragSource;
import java.awt.dnd.DragSourceAdapter;
import java.awt.dnd.DragSourceDragEvent;
import java.awt.dnd.DragSourceDropEvent;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Stream;

import static javax.swing.SwingUtilities.convertPointFromScreen;

/** A picture that follows one drag over the windows of the application, for where the system draws no drag image. */
final class Following extends DragSourceAdapter {
  private final Component dragged;
  private final JComponent picture;

  Following(Component dragged, Image image) {
    this.dragged = dragged;
    picture = new JComponent() {
      public boolean contains(int x, int y) {
        return false;
      }

      protected void paintComponent(Graphics pen) {
        Graphics2D faint = (Graphics2D) pen.create();
        faint.setComposite(AlphaComposite.SrcOver.derive(0.7f));
        faint.drawImage(image, 0, 0, null);
        faint.dispose();
      }
    };
    picture.setSize(image.getWidth(null), image.getHeight(null));
    DragSource.getDefaultDragSource().addDragSourceListener(this);
    DragSource.getDefaultDragSource().addDragSourceMotionListener(this);
  }

  public void dragMouseMoved(DragSourceDragEvent moved) {
    if (moved.getDragSourceContext().getComponent() != dragged) {
      gone();
      return;
    }
    JLayeredPane under = under(moved.getLocation());
    if (picture.getParent() != under) {
      hide();
      if (under != null) under.add(picture, JLayeredPane.DRAG_LAYER, 0);
    }
    if (under == null) return;
    Point at = moved.getLocation();
    convertPointFromScreen(at, under);
    picture.setLocation(at.x + 12, at.y + 12);
    picture.repaint();
  }

  public void dragDropEnd(DragSourceDropEvent end) {
    gone();
  }

  private void gone() {
    DragSource.getDefaultDragSource().removeDragSourceListener(this);
    DragSource.getDefaultDragSource().removeDragSourceMotionListener(this);
    hide();
  }

  private void hide() {
    if (picture.getParent() instanceof JComponent in) {
      in.remove(picture);
      in.repaint(picture.getBounds());
    }
  }

  /** Java does not say which window is on top: one is above its owner, and else the active one is. */
  private static JLayeredPane under(Point screen) {
    return Arrays.stream(Window.getWindows())
        .filter(window -> window.isShowing() && window instanceof RootPaneContainer)
        .filter(window -> {
          Point at = new Point(screen);
          JLayeredPane pane = ((RootPaneContainer) window).getLayeredPane();
          convertPointFromScreen(at, pane);
          return pane.contains(at);
        })
        .max(Comparator.<Window>comparingLong(window -> Stream.iterate(window.getOwner(), o -> o != null, Window::getOwner).count())
            .thenComparing(Window::isActive))
        .map(window -> ((RootPaneContainer) window).getLayeredPane())
        .orElse(null);
  }
}

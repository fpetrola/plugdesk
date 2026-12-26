package dev.plugdesk.desk;

import javax.swing.JComponent;
import javax.swing.JDesktopPane;
import javax.swing.JInternalFrame;
import java.awt.Rectangle;
import java.beans.PropertyVetoException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Free windows inside the desk, each in a frame of its own. */
public class Mdi implements Layout {

  private final JDesktopPane desktop = new JDesktopPane();
  private final Map<JComponent, JInternalFrame> frames = new IdentityHashMap<>();

  @Override
  public JDesktopPane area() {
    return desktop;
  }

  @Override
  public void show(String title, JComponent window, Window.Side prefers) {
    JInternalFrame frame = frames.computeIfAbsent(shownIn(window), inside -> framed(title, inside));
    if (frame.getParent() == null) {
      desktop.add(frame);
      fitInside(frame);
    }
    frame.setVisible(true);
    frame.toFront();
    try {
      frame.setSelected(true);
    } catch (PropertyVetoException refused) {
      // shown either way
    }
  }

  @Override
  public boolean shows(JComponent window) {
    JInternalFrame frame = frames.get(window);
    return frame != null && !frame.isClosed();
  }

  @Override
  public List<JComponent> backToFront() {
    List<JComponent> shown = new ArrayList<>();
    for (JInternalFrame frame : desktop.getAllFrames())
      frames.forEach((window, its) -> {
        if (its == frame) shown.addFirst(window);
      });
    return shown;
  }

  @Override
  public Rectangle placeOf(JComponent window) {
    return frames.get(window).getNormalBounds();
  }

  @Override
  public void place(JComponent window, Rectangle place) {
    frames.get(window).setBounds(place);
  }

  /** The frame that window is shown in: itself when it is one, the one made around it otherwise; null when it was never shown. */
  public JInternalFrame frameOf(JComponent window) {
    return frames.get(window);
  }

  /** The window shown in that frame: what was put in it, or the frame itself when it came as one. */
  public JComponent shownIn(JComponent frame) {
    return frames.entrySet().stream().filter(one -> one.getValue() == frame).map(Map.Entry::getKey).findFirst().orElse(frame);
  }

  /** A window that arrives bigger than the desk, or past its edge, is brought within it: a border off screen cannot be dragged back. */
  private void fitInside(JInternalFrame frame) {
    if (desktop.getWidth() <= 0 || desktop.getHeight() <= 0) return;
    int width = Math.min(frame.getWidth(), desktop.getWidth());
    int height = Math.min(frame.getHeight(), desktop.getHeight());
    frame.setBounds(Math.clamp(frame.getX(), 0, desktop.getWidth() - width),
        Math.clamp(frame.getY(), 0, desktop.getHeight() - height), width, height);
  }

  private static JInternalFrame framed(String title, JComponent inside) {
    if (inside instanceof JInternalFrame frame) return frame;
    JInternalFrame frame = new JInternalFrame(title, true, true, true, true);
    frame.add(inside);
    frame.pack();
    return frame;
  }
}

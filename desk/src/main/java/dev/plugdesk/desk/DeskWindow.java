package dev.plugdesk.desk;

import dev.plugdesk.app.Configuration;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JMenuBar;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * The window the desk lives in: where it was last time, or in the middle of the screen the first time; and closing it,
 * however it is closed, stopping the application from outside included, keeps where it is, lets the application keep
 * what it keeps, and writes the settings down.
 */
public final class DeskWindow {
  private DeskWindow() {
  }

  public static JFrame open(String title, JComponent desk, JMenuBar menus, Runnable keeping) {
    return open(title, desk, menus, () -> true, keeping);
  }

  /** The same, asked first whether it may be closed; stopping the application from outside does not ask. */
  public static JFrame open(String title, JComponent desk, JMenuBar menus, BooleanSupplier mayLeave, Runnable keeping) {
    JFrame frame = new JFrame(title);
    frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    frame.setJMenuBar(menus);
    frame.setContentPane(desk);
    Rectangle place = DeskConfiguration.kept().place();
    if (place != null) frame.setBounds(place);
    else frame.setBounds(centred(1200, 800));
    FutureTask<Void> leaving = new FutureTask<>(() -> {
      DeskConfiguration.kept().place(frame.getBounds());
      if (frame.getContentPane() instanceof Workbench workbench) DeskConfiguration.kept().keep(workbench.arrangement());
      keeping.run();
      Configuration.shared().save();
    }, null);
    frame.addWindowListener(closing(frame::setDefaultCloseOperation, mayLeave, leaving));
    Runtime.getRuntime().addShutdownHook(whenStopped(leaving));
    frame.setVisible(true);
    if (desk instanceof Workbench workbench) arranged(frame, workbench);
    return frame;
  }

  static WindowListener closing(IntConsumer onClose, BooleanSupplier mayLeave, Runnable leaving) {
    return new WindowAdapter() {
      @Override
      public void windowClosing(WindowEvent e) {
        boolean may = mayLeave.getAsBoolean();
        onClose.accept(may ? JFrame.EXIT_ON_CLOSE : JFrame.DO_NOTHING_ON_CLOSE);
        if (may) leaving.run();
      }
    };
  }

  /** What waits for that to be done on the window's thread, which does it once; not for long: it may be stuck, or be what is stopping the application. */
  static Thread whenStopped(FutureTask<Void> leaving) {
    return new Thread(() -> {
      SwingUtilities.invokeLater(leaving);
      try {
        leaving.get(5, TimeUnit.SECONDS);
      } catch (InterruptedException | ExecutionException | TimeoutException notKept) {
        System.err.println("The desk was not kept:");
        notKept.printStackTrace();
      }
    });
  }

  /** Whatever files a person lets go of over the desk are handed over, one by one, as files. */
  public static void dropping(JComponent desk, java.util.function.Consumer<java.io.File> handed) {
    desk.setTransferHandler(new javax.swing.TransferHandler() {
      @Override
      public boolean canImport(TransferSupport dropped) {
        return dropped.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
      }

      @Override
      public boolean importData(TransferSupport dropped) {
        java.util.List<java.io.File> files = Carried.files(dropped.getTransferable());
        files.forEach(handed);
        return !files.isEmpty();
      }
    });
  }

  /**
   * Puts a desk in a window that had something else, such as what it said while the desk was being made: with its
   * menus, and its layout arranged as it was kept.
   */
  public static void put(JFrame frame, Workbench desk) {
    frame.setJMenuBar(desk.menus());
    frame.setContentPane(desk);
    arranged(frame, desk);
  }

  /** Arranged once the window has given the desk its size: a divider put before that would move again. */
  private static void arranged(JFrame frame, Workbench desk) {
    frame.validate();
    DeskConfiguration.kept().arrange(desk.arrangement());
  }

  /**
   * An application whose desk is what its plugins bring: the plugins of its home started, a desk of what they and the
   * application offer, in its window. Everything else, menus included, arrives as plugins.
   */
  public static void start(String title, Layout layout, Actions... own) {
    SwingUtilities.invokeLater(() -> {
      Workbench desk = Workbench.of(dev.plugdesk.app.Plugins.managing(), layout, own);
      open(title, desk, desk.menus(), () -> { });
    });
  }

  /** Closes the window that has this in it, the same as its close button does. */
  public static void close(Component inside) {
    java.awt.Window window = SwingUtilities.getWindowAncestor(inside);
    if (window != null) window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
  }

  private static Rectangle centred(int width, int height) {
    Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds();
    return new Rectangle(screen.x + (screen.width - width) / 2, screen.y + (screen.height - height) / 2, width, height);
  }
}

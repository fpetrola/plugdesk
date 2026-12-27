package dev.plugdesk.desk;

import org.junit.jupiter.api.Test;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeskWindowTest {

  /** A signal, a session ending, an IDE's stop button: none closes the window, and the desk is kept all the same. */
  @Test
  void whatIsKeptOnClosingIsKeptWhenStoppedFromOutsideAndOnlyOnce() throws Exception {
    List<Boolean> kept = new ArrayList<>();
    FutureTask<Void> leaving = new FutureTask<>(() -> kept.add(SwingUtilities.isEventDispatchThread()), null);
    Thread stopped = DeskWindow.whenStopped(leaving);

    stopped.start();
    stopped.join();
    SwingUtilities.invokeAndWait(leaving);

    assertEquals(List.of(true), kept);
  }

  @Test
  void aDeskThatMayNotBeLeftStaysOpenAndKeepsNothing() {
    List<Object> done = new ArrayList<>();
    DeskWindow.closing(done::add, () -> false, () -> done.add("kept")).windowClosing(null);
    DeskWindow.closing(done::add, () -> true, () -> done.add("kept")).windowClosing(null);
    assertEquals(List.of(JFrame.DO_NOTHING_ON_CLOSE, JFrame.EXIT_ON_CLOSE, "kept"), done);
  }

  @Test
  void whyItWasNotKeptIsSaidWithWhereItHappened() throws Exception {
    PrintStream before = System.err;
    ByteArrayOutputStream said = new ByteArrayOutputStream();
    System.setErr(new PrintStream(said));
    try {
      Thread stopped = DeskWindow.whenStopped(new FutureTask<>(() -> List.of().getFirst(), null));
      stopped.start();
      stopped.join();
    } finally {
      System.setErr(before);
    }
    assertTrue(said.toString().contains("at " + DeskWindowTest.class.getName()), said.toString());
  }
}

package dev.plugdesk.desk;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeepingWindowsTest {

  record Labelling(String path) implements Window {
    public JComponent open() {
      return new JLabel("new");
    }
  }

  private static final List<Action> OFFERED = List.of(new Labelling("Window/Notes"), new Labelling("Window/Log"));

  @Test
  void aWindowBiggerThanTheDeskOpensWithinIt() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Mdi mdi = new Mdi();
      mdi.area().setSize(800, 600);
      JLabel big = new JLabel("big");
      big.setPreferredSize(new java.awt.Dimension(1150, 700));

      mdi.show("Big", big, Window.Side.FREE);

      Rectangle place = mdi.placeOf(big);
      assertEquals(new Rectangle(0, 0, 800, 600), place, "every border where it can be dragged");
    });
  }

  @Test
  void theDeskComesBackAsItWasLeft() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Mdi mdi = new Mdi();
      Workbench desk = new Workbench(mdi, OFFERED, List.of());
      ((JLabel) desk.window("Window/Notes").orElseThrow()).setText("written");
      mdi.place(desk.window("Window/Notes").orElseThrow(), new Rectangle(10, 20, 300, 200));
      mdi.place(desk.window("Window/Log").orElseThrow(), new Rectangle(50, 60, 400, 100));

      List<Map<String, String>> kept = desk.keep();
      Mdi again = new Mdi();
      Workbench another = new Workbench(again, OFFERED, List.of());
      another.bringBack(kept);

      assertEquals(List.of(
          Map.of(Desk.NAME, "Window/Notes", "says", "written", "place", "10,20,300,200"),
          Map.of(Desk.NAME, "Window/Log", "says", "new", "place", "50,60,400,100")), kept, "from the back to the front");
      assertEquals(kept, another.keep(), "and the same again on the desk it came back on");
    });
  }

  /** A desk that deals in frames puts in front the frame it was given: known twice, it lost its name half of the times. */
  @Test
  void aWindowShownAgainByItsFrameIsStillThatWindow() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Mdi mdi = new Mdi();
      JLabel notes = new JLabel("notes");
      mdi.show("Notes", notes, Window.Side.FREE);

      mdi.show("Notes", mdi.frameOf(notes), Window.Side.FREE);

      assertEquals(List.of(notes), mdi.backToFront());
      assertEquals(notes, mdi.shownIn(mdi.frameOf(notes)));
    });
  }

  @Test
  void aWindowTheDeskDidNotOpenIsNotKept() {
    Workbench desk = new Workbench(new Mdi(), OFFERED, List.of());

    assertEquals(Map.of(), desk.inside(new JLabel("loose")));
  }
}

package dev.plugdesk.standard.suggestions;

import dev.plugdesk.desk.Action;
import dev.plugdesk.desk.Shelves;
import dev.plugdesk.desk.Mdi;
import dev.plugdesk.desk.Workbench;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CatalogueTest {

  record Thing(String path, String description) implements Action {
    public void run() {
    }
  }

  @Test
  void whatSaysWhatItIsIsOnTheShelfOfItsMenuAndFoundByWhatItDoes() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Workbench desk = new Workbench(new Mdi(), List.of(new Thing("Shelved/Equipment/Disks/Beta", "four drives"),
          new Thing("Shelved/Equipment/Sound/Covox", "plays samples"), new Thing("File/Quit", null)), List.of());
      Shelves<Action> catalogue = Catalogue.shelves(desk);

      catalogue.shelf("Disks");
      assertEquals(List.of("Beta"), catalogue.shown());
      catalogue.shelf(Catalogue.EVERYTHING);
      assertEquals(List.of("Beta", "Covox"), catalogue.shown(), "what does not say what it is is not in it");
      catalogue.type("samples");
      assertEquals(List.of("Covox"), catalogue.shown());
    });
  }

  @Test
  void aCardDraggedAwayCarriesWhatItDoes() {
    Action thing = new Thing("Shelved/Equipment/Sound/Covox", "plays samples");
    assertEquals(thing, new Catalogue(new Workbench(new Mdi(), List.of(thing), List.of())).carried(thing));
  }
}

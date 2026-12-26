package dev.plugdesk.desk;

import org.junit.jupiter.api.Test;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.InvalidDnDOperationException;
import java.io.File;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CarriedTest {
  private record Thing(Runnable unserializable) {
  }

  @Test
  void whatIsCarriedComesBackItselfAsWhatItIs() throws Exception {
    Thing thing = new Thing(() -> { });
    Transferable carried = new Carried(thing);
    assertTrue(Carried.carries(carried));
    assertSame(thing, Carried.as(carried, Thing.class).orElseThrow());
    assertSame(thing, carried.getTransferData(carried.getTransferDataFlavors()[0]));
    assertEquals(Optional.empty(), Carried.as(carried, String.class));
    assertEquals(List.of(), Carried.files(carried));
    assertThrows(java.awt.datatransfer.UnsupportedFlavorException.class,
        () -> carried.getTransferData(DataFlavor.stringFlavor));
  }

  @Test
  void theFilesOfAFileManagerAreAnswered() {
    Transferable dragged = fileList(() -> List.of(new File("a"), new File("b")));
    assertTrue(Carried.carries(dragged));
    assertEquals(List.of(new File("a"), new File("b")), Carried.files(dragged));
    assertEquals(Optional.empty(), Carried.as(dragged, Thing.class));
  }

  @Test
  void anythingElseOrWhatCannotBeReadIsNothing() {
    Transferable text = new StringSelection("seven");
    assertFalse(Carried.carries(text));
    assertEquals(Optional.empty(), Carried.as(text, String.class));
    assertEquals(List.of(), Carried.files(text));
    assertEquals(List.of(), Carried.files(fileList(() -> {
      throw new InvalidDnDOperationException("not yet");
    })));
  }

  private static Transferable fileList(Supplier<List<File>> files) {
    return new Transferable() {
      public DataFlavor[] getTransferDataFlavors() {
        return new DataFlavor[] {DataFlavor.javaFileListFlavor};
      }

      public boolean isDataFlavorSupported(DataFlavor flavor) {
        return DataFlavor.javaFileListFlavor.equals(flavor);
      }

      public Object getTransferData(DataFlavor flavor) {
        return files.get();
      }
    };
  }
}

package dev.plugdesk.desk;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.InvalidDnDOperationException;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** Both ends of a drag: any object of this virtual machine, whatever loader its class came from, and the files a file manager drags. */
public record Carried(Object thing) implements Transferable {
  private static final DataFlavor OBJECT;

  static {
    try {
      OBJECT = new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType + ";class=java.lang.Object");
    } catch (ClassNotFoundException everyMachineHasIt) {
      throw new ExceptionInInitializerError(everyMachineHasIt);
    }
  }

  public DataFlavor[] getTransferDataFlavors() {
    return new DataFlavor[] {OBJECT};
  }

  public boolean isDataFlavorSupported(DataFlavor flavor) {
    return OBJECT.equals(flavor);
  }

  public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
    if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
    return thing;
  }

  /** Whether it is of a kind that can be read here, which may be known before it can be read. */
  public static boolean carries(Transferable dragged) {
    return dragged.isDataFlavorSupported(OBJECT) || dragged.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
  }

  public static <T> Optional<T> as(Transferable dragged, Class<T> kind) {
    return read(dragged, OBJECT).filter(kind::isInstance).map(kind::cast);
  }

  public static List<File> files(Transferable dragged) {
    return read(dragged, DataFlavor.javaFileListFlavor).map(list -> ((List<?>) list).stream().map(File.class::cast).toList())
        .orElse(List.of());
  }

  private static Optional<Object> read(Transferable dragged, DataFlavor flavor) {
    if (!dragged.isDataFlavorSupported(flavor)) return Optional.empty();
    try {
      return Optional.of(dragged.getTransferData(flavor));
    } catch (UnsupportedFlavorException | IOException | InvalidDnDOperationException notReadable) {
      System.err.println("What is dragged cannot be read: " + notReadable);
      return Optional.empty();
    }
  }
}

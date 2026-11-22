package dev.plugdesk.desk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}

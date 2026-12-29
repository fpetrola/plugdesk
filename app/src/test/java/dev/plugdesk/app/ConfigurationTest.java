/*
 * Copyright (c) 2023-2026 Fernando Damian Petrola
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package dev.plugdesk.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What the one configuration file promises: the defaults live in the classes, the file carries
 * only what someone changed, and a section this build does not know is kept rather than lost.
 */
class ConfigurationTest {
  /** A section with something nested in it, which is where a default is easiest to lose. */
  @Section("sound")
  public static class SoundSection {
    public boolean enabled = true;
    public String device = "buffer=8192";
    public Level volume = new Level();
  }

  public static class Level {
    public int left = 70;
    public int right = 70;
  }

  @Section("sound")
  public static class AlsoCallsItselfSound {
  }

  @Section("screen")
  public static class ScreenSection {
    public String filter = "none";
  }


  @Test
  void aFileThatNamesOneSettingKeepsEveryOtherDefault(@TempDir Path dir) throws Exception {
    File file = write(dir, """
        { "sound": { "device": "alsa", "volume": { "right": 20 } } }""");

    SoundSection sound = new Configuration(file).of(SoundSection.class);

    assertEquals("alsa", sound.device, "what the file said");
    assertTrue(sound.enabled, "a setting the file does not name keeps the class's default");
    assertEquals(20, sound.volume.right, "and inside a nested one");
    assertEquals(70, sound.volume.left, "whose other defaults are kept too");
  }

  @Test
  void aSectionThisBuildDoesNotKnowIsKept(@TempDir Path dir) throws Exception {
    File file = write(dir, """
        { "sound": { "device": "alsa" }, "divide": { "eprom": "divide.rom" } }""");

    Configuration configuration = new Configuration(file);
    configuration.of(SoundSection.class).enabled = false;
    configuration.save();

    String saved = Files.readString(file.toPath());
    assertTrue(saved.contains("\"divide\""), "a section nobody asked for survives: " + saved);
    assertTrue(saved.contains("divide.rom"), "with what it held");
    assertFalse(new Configuration(file).of(SoundSection.class).enabled, "and what was changed was written");
  }

  @Test
  void everyoneAskingForASectionGetsTheSameOne(@TempDir Path dir) throws Exception {
    Configuration configuration = new Configuration(write(dir, "{}"));
    assertSame(configuration.of(ScreenSection.class), configuration.of(ScreenSection.class),
        "a setting one part changes is the setting the other part reads");
  }

  @Test
  void twoClassesCannotCallThemselvesTheSameSection(@TempDir Path dir) throws Exception {
    Configuration configuration = new Configuration(write(dir, "{}"));
    configuration.of(SoundSection.class);
    assertThrows(IllegalStateException.class, () -> configuration.of(AlsoCallsItselfSound.class));
  }

  /** A plugin taken out and brought back is read by a new loader: its section is the same one, with what it held. */
  @Test
  void theSameClassLoadedAgainTakesOverItsSectionWithWhatItHeld(@TempDir Path dir) throws Exception {
    Configuration configuration = new Configuration(write(dir, "{}"));
    configuration.of(ScreenSection.class).filter = "crt";

    Class<?> again = loadedAgain(ScreenSection.class);
    Object section = configuration.of(again);

    assertNotSame(ScreenSection.class, again);
    assertEquals("crt", again.getField("filter").get(section));
  }

  private static Class<?> loadedAgain(Class<?> type) throws Exception {
    byte[] bytes;
    try (var in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
      bytes = in.readAllBytes();
    }
    return new ClassLoader(type.getClassLoader()) {
      Class<?> define() {
        return defineClass(type.getName(), bytes, 0, bytes.length);
      }
    }.define();
  }

  @Test
  void aFileThatCannotBeReadStartsFromTheDefaultsRatherThanNotStarting(@TempDir Path dir) throws Exception {
    assertTrue(new Configuration(write(dir, "this is not json")).of(SoundSection.class).enabled);
    assertTrue(new Configuration(write(dir, "")).of(SoundSection.class).enabled, "an empty file, which is what a file that was just made is");
    assertTrue(new Configuration(write(dir, "[1, 2]")).of(SoundSection.class).enabled, "and something that parses but is not a configuration");
  }



  /** The shape the desktop's section has: the one section that was once the whole file. */
  @Section(value = "desktop", wasTheWholeFile = true)
  public static class DesktopSection {
    public String lastOpenDirectory;
    public List<String> recentFiles = new java.util.ArrayList<>();
    public boolean turboByDefault;
  }

  /**
   * The file was the desktop's alone before it had sections. Somebody who has been using this has
   * favourites and recent files in it, and a build that keeps more than one thing in there must not
   * be the build that loses them.
   */
  @Test
  void aFileFromBeforeThereWereSectionsIsStillTheDesktopsOwn(@TempDir Path dir) throws Exception {
    File old = write(dir, """
        { "lastOpenDirectory": "/games", "recentFiles": ["jsw.z80"], "turboByDefault": true }""");

    DesktopSection desktop = new Configuration(old).of(DesktopSection.class);

    assertEquals("/games", desktop.lastOpenDirectory);
    assertEquals(List.of("jsw.z80"), desktop.recentFiles);
    assertTrue(desktop.turboByDefault);
  }

  /** And saving moves it: what was the whole file is under the section's name and nowhere else. */
  @Test
  void savingAFileFromBeforeThereWereSectionsMovesItUnderItsName(@TempDir Path dir) throws Exception {
    File old = write(dir, """
        { "lastOpenDirectory": "/games", "turboByDefault": true }""");

    Configuration configuration = new Configuration(old);
    configuration.of(DesktopSection.class).lastOpenDirectory = "/other";
    configuration.save();

    com.fasterxml.jackson.databind.JsonNode saved = new com.fasterxml.jackson.databind.ObjectMapper().readTree(old);
    assertEquals("/other", saved.get("desktop").get("lastOpenDirectory").asText());
    assertTrue(saved.get("desktop").get("turboByDefault").asBoolean(), "and what was there came with it");
    assertNull(saved.get("lastOpenDirectory"), "and the flat copy is gone from the root: " + saved);
  }

  /** And once it is a section, it is read as one and the flat file is not looked at again. */
  @Test
  void onceItIsASectionItIsReadAsOne(@TempDir Path dir) throws Exception {
    File file = write(dir, """
        { "lastOpenDirectory": "/old", "desktop": { "lastOpenDirectory": "/new" } }""");

    Configuration configuration = new Configuration(file);
    assertEquals("/new", configuration.of(DesktopSection.class).lastOpenDirectory);

    configuration.save();
    assertNull(new com.fasterxml.jackson.databind.ObjectMapper().readTree(file).get("lastOpenDirectory"),
        "and saving takes the copy nobody reads with it, so a file already saying it twice says it once");
  }

  @Section("radio")
  public static class RadioSection {
    public boolean on = true;
  }

  @Section("radio.tuner")
  public static class TunerSection {
    public int station = 3;
  }

  /**
   * A name says where a section sits, so what belongs inside something is inside it rather than
   * beside it under a name with a dot in. A section that holds others is written without taking
   * them with it.
   */
  @Test
  void aSectionInsideAnotherIsInsideItInTheFile(@TempDir Path dir) throws Exception {
    File file = write(dir, """
        { "radio": { "on": false, "tuner": { "station": 7 } } }""");

    Configuration configuration = new Configuration(file);
    assertFalse(configuration.of(RadioSection.class).on, "the outer one");
    assertEquals(7, configuration.of(TunerSection.class).station, "and the one inside it");

    configuration.of(TunerSection.class).station = 9;
    configuration.save();

    Configuration again = new Configuration(file);
    assertEquals(9, again.of(TunerSection.class).station);
    assertFalse(again.of(RadioSection.class).on, "writing the inner one did not take the outer one with it");
  }

  /** A device knows no section: its module names its properties, and the file sets them. */
  public static class Knob {
    private int level = 70;

    public int level() {
      return level;
    }

    public void setLevel(int level) {
      this.level = level;
    }
  }

  @Test
  void aPropertyTheFileLeavesOutKeepsWhatTheDeviceWasBuiltWith(@TempDir Path dir) throws Exception {
    File file = write(dir, """
        { "covox": { "other": 1 } }""");
    Knob knob = new Knob();
    new Configuration(file).fill("covox", knob, "level");
    assertEquals(70, knob.level());
  }

  @Section("slow")
  public static class SlowSection {
    static Runnable whileWritten = () -> { };

    public int getStation() {
      whileWritten.run();
      return 3;
    }
  }

  @Test
  void aSectionAskedForWhileAnotherThreadSaves(@TempDir Path dir) throws Exception {
    Configuration configuration = new Configuration(write(dir, "{}"));
    configuration.of(SlowSection.class);
    Thread machine = new Thread(() -> configuration.of(ScreenSection.class));
    SlowSection.whileWritten = () -> {
      try {
        machine.start();
        machine.join(500);
      } catch (InterruptedException cannot) {
        throw new AssertionError(cannot);
      }
    };
    try {
      configuration.save();
    } finally {
      SlowSection.whileWritten = () -> { };
      machine.join();
    }
  }

  @Section("asks")
  public static class AsksForAnother implements Configuration.Saves {
    @Override
    public void savedBy(Configuration configuration) {
      configuration.of(ScreenSection.class);
    }
  }

  @Test
  void aSectionCanAskForAnotherWhileItIsBeingMade(@TempDir Path dir) throws Exception {
    Configuration configuration = new Configuration(write(dir, "{}"));
    assertSame(configuration.of(AsksForAnother.class), configuration.of(AsksForAnother.class));
  }

  @Test
  void theFileIsReplacedAndNeverRewrittenInPlace(@TempDir Path dir) throws Exception {
    File file = write(dir, "{\"kept\":1}");
    Path before = Files.createLink(dir.resolve("before"), file.toPath());

    new Configuration(file).save();

    assertEquals("{\"kept\":1}", Files.readString(before), "a cut halfway would have left the old one whole");
    assertEquals(List.of("before", "config.json"), names(dir), "and no temporary is left");
  }

  @Test
  void aLinkedFileStaysALinkAndKeepsItsPermissions(@TempDir Path dir) throws Exception {
    Path real = Files.createDirectory(dir.resolve("dotfiles")).resolve("oozx.json");
    Path link = Files.createSymbolicLink(dir.resolve("config.json"), dir.relativize(real));

    new Configuration(link.toFile()).save();
    assertTrue(Files.isSymbolicLink(link) && Files.isRegularFile(real), "a link to a file not there yet makes it");

    Files.setPosixFilePermissions(real, PosixFilePermissions.fromString("rw-r-----"));
    Configuration configuration = new Configuration(link.toFile());
    configuration.setValue("machine", "model", "128");
    configuration.save();

    assertTrue(Files.isSymbolicLink(link));
    assertTrue(Files.readString(real).contains("128"));
    assertEquals("rw-r-----", PosixFilePermissions.toString(Files.getPosixFilePermissions(real)));
  }

  @Test
  void aSaveThatFailsLeavesNoTemporary(@TempDir Path dir) throws Exception {
    Path inTheWay = Files.createDirectories(dir.resolve("config.json/something"));

    assertThrows(UncheckedIOException.class, new Configuration(inTheWay.getParent().toFile())::save);

    assertEquals(List.of("config.json"), names(dir));
  }

  @Test
  void aFileThatCannotBeReadIsSetAsideRatherThanWrittenOver(@TempDir Path dir) throws Exception {
    for (String broken : List.of("{ \"favorites\": [", "[1, 2]")) {
      Path home = Files.createTempDirectory(dir, "home");
      Configuration configuration = new Configuration(write(home, broken));
      configuration.save();
      configuration.save();

      List<String> names = names(home);
      assertEquals(2, names.size(), "set aside once: " + names);
      assertEquals(broken, Files.readString(home.resolve(names.get(1))));
    }
  }

  private static List<String> names(Path dir) throws Exception {
    try (var files = Files.list(dir)) {
      return files.map(file -> file.getFileName().toString()).sorted().toList();
    }
  }

  private static File write(Path dir, String json) throws Exception {
    File file = dir.resolve("config.json").toFile();
    Files.writeString(file.toPath(), json);
    return file;
  }
}
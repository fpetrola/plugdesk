package dev.plugdesk.app;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class WhereAPluginComesFromTest {
  @TempDir
  Path person;
  private final String home = System.setProperty("user.home", "");
  private final String read = System.setProperty("sample.plugins", "on");

  @AfterEach
  void asItWas() {
    System.setProperty("user.home", home);
    System.setProperty("sample.plugins", read);
  }

  @Test
  void aJarOfTheFolderIsReadAgainOnlyWhenItChanged() throws IOException {
    System.setProperty("user.home", person.toString());
    Path jar = Files.createDirectories(Configuration.home().toPath().resolve("plugins")).resolve("one-1.0.0.jar");
    FileTime then = FileTime.fromMillis(1_000_000);
    write(jar, 'a', then);
    WhereAPluginComesFrom source = new WhereAPluginComesFrom();
    String first = source.artifacts().get(0).sha256();

    write(jar, 'b', then);
    assertEquals(first, source.artifacts().get(0).sha256(), "asked for at every menu: the bytes are not read each time");

    write(jar, 'b', FileTime.fromMillis(2_000_000));
    assertNotEquals(first, source.artifacts().get(0).sha256(), "another jar in its place is another plugin");
  }

  @Test
  void aJarOfTheFolderTakenOutStaysOutUntilAnotherIsDropped() throws IOException {
    System.setProperty("user.home", person.toString());
    Path jar = Files.createDirectories(Plugins.folder()).resolve("one-1.0.0.jar");
    write(jar, 'a', FileTime.fromMillis(1_000_000));
    assertTrue(Plugins.pluggedIn().contains("one"));

    Plugins.remove("one");
    assertFalse(Plugins.readWhatArrived());
    assertFalse(Plugins.pluggedIn().contains("one"));

    write(jar, 'a', FileTime.fromMillis(2_000_000));
    assertTrue(Plugins.readWhatArrived());
    assertTrue(Plugins.pluggedIn().contains("one"));
  }

  private static void write(Path jar, char content, FileTime modified) throws IOException {
    Manifest manifest = new Manifest();
    manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
    manifest.getMainAttributes().putValue("Plugin-Id", "one");
    manifest.getMainAttributes().putValue("Plugin-Version", "1.0.0");
    try (OutputStream file = Files.newOutputStream(jar); JarOutputStream out = new JarOutputStream(file, manifest)) {
      out.setLevel(0);
      ZipEntry entry = new ZipEntry("content");
      entry.setLastModifiedTime(FileTime.fromMillis(0));
      out.putNextEntry(entry);
      out.write(content);
    }
    Files.setLastModifiedTime(jar, modified);
  }
}

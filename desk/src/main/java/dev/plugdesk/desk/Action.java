package dev.plugdesk.desk;

import dev.crystal.plugins.api.Offers;
import dev.crystal.plugins.api.RoleInterface;

import javax.swing.Icon;
import javax.swing.KeyStroke;
import java.util.List;
import java.util.Optional;

/**
 * Something a person can do, wherever the desk offers it: an item in a menu, its keys, and a button when it has an
 * icon. The desk has no menus of its own: they are the paths of what is offered.
 */
@RoleInterface
public interface Action {

  /** Where it goes in the menus, each menu followed by a slash, and its own name last: {@code File/Open...}. */
  String path();

  /** A name as one step of a path: a slash in it would read as two, so it becomes the slash that is not one. */
  static String step(String name) {
    return name.replace('/', '\u2215');
  }

  void run();

  default String text() {
    return path().substring(path().lastIndexOf('/') + 1);
  }

  /** What it does, in a few words, for whoever looks for it by what it does: what its offer says, or null. */
  default String description() {
    return offered().map(Offers::description).filter(said -> !said.isEmpty()).orElse(null);
  }

  /** The shelf a catalogue puts it on: the one its offer names, or else the menu it is in. */
  default String shelf() {
    String place = offered().map(Offers::value).filter(value -> value.contains("/")).orElse(path());
    String menu = place.substring(0, Math.max(0, place.lastIndexOf('/')));
    return menu.substring(menu.lastIndexOf('/') + 1);
  }

  /** Whether choosing it does something; not for what a plugin brings that works by itself. */
  default boolean opens() {
    return true;
  }

  /** The class whose offer this is, so that what the plugins say they offer is not said twice. */
  default String offeredBy() {
    return kind() == null ? null : kind().getName();
  }

  /** The class of what it is: the one whose offer it is and whose jar carries its pictures; null when it is not here. */
  default Class<?> kind() {
    return getClass();
  }

  /** Which of plugdesk's drawings stands for it where there is no picture of it: an icon under icons/tabler, or null. */
  default String symbol() {
    return offered().map(Offers::icon).filter(said -> !said.isEmpty()).orElse(null);
  }

  /** What the class of what it is says it offers. */
  private Optional<Offers> offered() {
    return Optional.ofNullable(kind()).map(type -> type.getAnnotation(Offers.class));
  }

  /** Whether what it does is of that role, here or not yet. */
  default boolean is(Class<?> role) {
    return kind() != null && role.isAssignableFrom(kind());
  }

  /** Brings what it needs and then runs that instead of what it does; with nothing to bring, at once. */
  default void bringThen(Runnable then) {
    then.run();
  }

  /** The keys that do it; the first is the one a menu shows. */
  default List<KeyStroke> keys() {
    return List.of();
  }

  /** With one, it is also a button on the bar. */
  default Icon icon() {
    return null;
  }

  /** Lower goes first, in its menu and on the bar; a separator goes between hundreds. */
  default int place() {
    return 100;
  }

  /** The plugin that has to be brought before this can be done, or null when it can be done now. */
  default String needs() {
    return null;
  }

  /** How a catalogue outside the application knows it, as {@code catalogue:id}; null when none does. */
  default String known() {
    return offered().map(Offers::known).filter(said -> !said.isEmpty()).orElse(null);
  }

  /** Where a picture of what it opens is: the one the build drew into its jar, or null. */
  default String picture() {
    return carried(".png");
  }

  /** The pictures of the real one, copied into its jar from the catalogues outside when it was built: none waits for them. */
  default List<String> picturesOfTheRealOne() {
    return java.util.stream.IntStream.iterate(1, i -> i + 1).mapToObj(i -> carried(".real-" + i + ".jpg"))
        .takeWhile(java.util.Objects::nonNull).toList();
  }

  /** A picture its jar carries under its class's name with that ending, or null. */
  private String carried(String ending) {
    if (kind() == null) return null;
    java.net.URL at = kind().getResource("/META-INF/pictures/" + kind().getName() + ending);
    return at == null ? null : at.toString();
  }

  /** The plugin it came in, for taking it out again; null when the application itself brought it. */
  default String broughtBy() {
    return dev.plugdesk.app.Plugins.whoBrought(offeredBy());
  }

  /** Whether it is on, for something that is either on or off; null for anything else. */
  default Boolean ticked() {
    return null;
  }
}
